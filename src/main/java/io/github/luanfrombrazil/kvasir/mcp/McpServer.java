package io.github.luanfrombrazil.kvasir.mcp;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.luanfrombrazil.kvasir.json.Json;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * The MCP server of the app (M-1): it runs inside the open app, only on this computer
 * (127.0.0.1), and answers MCP clients such as Claude Desktop and Claude Code over Streamable
 * HTTP, with plain JSON answers. Every request carries the token of Configurações (M-12).
 *
 * <p>It speaks both eras of the protocol: the stateless one of 2026-07-28 (server/discover and
 * the version in each request's _meta) and the older ones that start with initialize.
 */
public final class McpServer implements AutoCloseable {

    public static final String PATH = "/mcp";
    static final String CURRENT = "2026-07-28";
    /** The versions this server speaks, newest first. */
    static final List<String> VERSIONS = List.of(CURRENT, "2025-11-25", "2025-06-18", "2025-03-26");
    private static final String VERSION_META = "io.modelcontextprotocol/protocolVersion";
    private static final int MAX_BODY = 8 * 1024 * 1024;

    private final McpTools tools;
    private final String token;
    private final String serverVersion;
    private HttpServer http;

    public McpServer(McpTools tools, String token, String serverVersion) {
        this.tools = tools;
        this.token = token;
        this.serverVersion = serverVersion;
    }

    /** Starts listening on 127.0.0.1 at this port; 0 takes a free one. */
    public void start(int port) throws IOException {
        http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        http.createContext(PATH, this::handle);
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.start();
    }

    public int port() {
        return http == null ? -1 : http.getAddress().getPort();
    }

    /** The address the clients use. */
    public String url() {
        return "http://127.0.0.1:" + port() + PATH;
    }

    @Override
    public void close() {
        if (http != null) {
            http.stop(0);
            http = null;
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            // Against DNS rebinding: a page of another site is refused (transport, Security).
            String origin = exchange.getRequestHeaders().getFirst("Origin");
            if (origin != null && !localOrigin(origin)) {
                send(exchange, 403, error(null, -32600, "Origin não permitida"));
                return;
            }
            if (!authorized(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.getResponseHeaders().add("WWW-Authenticate", "Bearer");
                send(exchange, 401, error(null, -32600, "Token inválido"));
                return;
            }
            if (!exchange.getRequestMethod().equals("POST")) {
                exchange.getResponseHeaders().add("Allow", "POST");
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            byte[] bytes = exchange.getRequestBody().readNBytes(MAX_BODY + 1);
            if (bytes.length > MAX_BODY) {
                send(exchange, 413, error(null, -32600, "Pedido grande demais"));
                return;
            }
            Object message;
            try {
                message = Json.parse(new String(bytes, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                send(exchange, 400, error(null, -32700, e.getMessage()));
                return;
            }
            if (message instanceof List<?> batch) {
                // Older clients may send several at once.
                List<Object> answers = new ArrayList<>();
                for (Object one : batch) {
                    Reply reply = answer(one, exchange);
                    if (reply.body() != null) {
                        answers.add(reply.body());
                    }
                }
                if (answers.isEmpty()) {
                    exchange.sendResponseHeaders(202, -1);
                } else {
                    send(exchange, 200, answers);
                }
                return;
            }
            Reply reply = answer(message, exchange);
            if (reply.body() == null) {
                exchange.sendResponseHeaders(202, -1);
            } else {
                send(exchange, reply.status(), reply.body());
            }
        }
    }

    record Reply(int status, Object body) {
    }

    private Reply answer(Object message, HttpExchange exchange) {
        if (!(message instanceof Map<?, ?> request) || !(request.get("method") instanceof String method)) {
            return new Reply(400, error(null, -32600, "Não é um pedido JSON-RPC"));
        }
        Object id = request.get("id");
        boolean notification = !request.containsKey("id");
        Map<?, ?> params = request.get("params") instanceof Map<?, ?> p ? p : Map.of();
        String header = exchange == null ? null : exchange.getRequestHeaders().getFirst("Mcp-Method");
        if (header != null && !header.equals(method)) {
            return new Reply(400, error(id, -32020, "Mcp-Method diferente do método"));
        }
        String requested = params.get("_meta") instanceof Map<?, ?> meta && meta.get(VERSION_META) instanceof String v ? v : null;
        if (requested != null && !VERSIONS.contains(requested)) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("supported", VERSIONS);
            data.put("requested", requested);
            return new Reply(400, error(id, -32022, "Unsupported protocol version", data));
        }
        if (notification) {
            return new Reply(202, null);
        }
        try {
            Object result = switch (method) {
                case "initialize" -> initialize(params);
                case "server/discover" -> discover();
                case "ping" -> complete(new LinkedHashMap<>());
                case "tools/list" -> {
                    Map<String, Object> list = complete(new LinkedHashMap<>());
                    list.put("tools", tools.list());
                    yield list;
                }
                case "tools/call" -> {
                    if (!(params.get("name") instanceof String name)) {
                        throw new Problem(-32602, "Falta o nome da ferramenta");
                    }
                    Map<?, ?> arguments = params.get("arguments") instanceof Map<?, ?> a ? a : Map.of();
                    McpTools.Result called = tools.call(name, arguments);
                    if (called == null) {
                        throw new Problem(-32602, "Unknown tool: " + name);
                    }
                    yield complete(called.toData());
                }
                case "prompts/list" -> {
                    Map<String, Object> list = complete(new LinkedHashMap<>());
                    list.put("prompts", McpPrompts.list());
                    yield list;
                }
                case "prompts/get" -> {
                    Map<?, ?> arguments = params.get("arguments") instanceof Map<?, ?> a ? a : Map.of();
                    Map<String, Object> prompt;
                    try {
                        prompt = params.get("name") instanceof String name ? McpPrompts.get(name, arguments) : null;
                    } catch (McpException e) {
                        throw new Problem(-32602, e.getMessage());
                    }
                    if (prompt == null) {
                        throw new Problem(-32602, "Unknown prompt: " + params.get("name"));
                    }
                    yield complete(prompt);
                }
                default -> throw new Problem(-32601, "Método desconhecido: " + method);
            };
            Map<String, Object> reply = new LinkedHashMap<>();
            reply.put("jsonrpc", "2.0");
            reply.put("id", id);
            reply.put("result", result);
            return new Reply(200, reply);
        } catch (Problem p) {
            return new Reply(p.code == -32601 ? 404 : 200, error(id, p.code, p.getMessage()));
        } catch (RuntimeException e) {
            return new Reply(200, error(id, -32603, "Erro interno: " + e.getMessage()));
        }
    }

    /** Answers a message as the HTTP layer would, for tests. */
    Object answer(Object message) {
        return answer(message, null).body();
    }

    /** The older handshake: the client's version when this server speaks it, else the newest older one. */
    private Map<String, Object> initialize(Map<?, ?> params) {
        String asked = params.get("protocolVersion") instanceof String v ? v : null;
        String chosen = asked != null && VERSIONS.contains(asked) && !asked.equals(CURRENT) ? asked : VERSIONS.get(1);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocolVersion", chosen);
        result.put("capabilities", Map.of("tools", Map.of("listChanged", false), "prompts", Map.of("listChanged", false)));
        result.put("serverInfo", info());
        result.put("instructions", INSTRUCTIONS);
        return result;
    }

    private Map<String, Object> discover() {
        Map<String, Object> result = complete(new LinkedHashMap<>());
        result.put("supportedVersions", VERSIONS);
        result.put("capabilities", Map.of("tools", Map.of(), "prompts", Map.of()));
        result.put("instructions", INSTRUCTIONS);
        result.put("ttlMs", 3_600_000);
        result.put("cacheScope", "public");
        result.put("_meta", Map.of("io.modelcontextprotocol/serverInfo", info()));
        return result;
    }

    private Map<String, Object> info() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("name", "kvasir");
        info.put("title", "Kvasir");
        info.put("version", serverVersion);
        return info;
    }

    /** What the AI is told about the app: how to read, and that every change is a draft (M-2). */
    static final String INSTRUCTIONS = """
            Kvasir é um app de estudo: cada trilha (curso, disciplina) tem cards num grafo de dependências, \
            cada card tem uma nota .tex ou .md, propriedades (estado, datas, tarefas) e baralhos de flashcards. \
            Você só vê as trilhas em que o usuário ligou "Disponível para agentes"; a Biblioteca inteira pode ser lida. \
            Nada que você muda é gravado direto: cada mudança vira uma proposta, desenhada no grafo do app como \
            um card fantasma, que o usuário aceita ou recusa uma a uma. Use list_tracks e get_track para \
            conhecer a estrutura antes de propor mudanças.""";

    private static Map<String, Object> complete(Map<String, Object> result) {
        result.put("resultType", "complete");
        return result;
    }

    private static final class Problem extends RuntimeException {
        final int code;

        Problem(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    private static Map<String, Object> error(Object id, int code, String message) {
        return error(id, code, message, null);
    }

    private static Map<String, Object> error(Object id, int code, String message, Object data) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        if (data != null) {
            error.put("data", data);
        }
        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("jsonrpc", "2.0");
        reply.put("id", id);
        reply.put("error", error);
        return reply;
    }

    private boolean authorized(String header) {
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return false;
        }
        byte[] given = header.substring(7).strip().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(given, token.getBytes(StandardCharsets.UTF_8));
    }

    static boolean localOrigin(String origin) {
        try {
            String host = URI.create(origin).getHost();
            return host != null && (host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]")
                    || host.equals("::1"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static void send(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}

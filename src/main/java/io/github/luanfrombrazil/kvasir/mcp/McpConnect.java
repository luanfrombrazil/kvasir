package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.json.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The button Conectar of Configurações (M-12): writes the address and the token of the server
 * into the configuration of Claude Code and of Claude Desktop installed on this computer, under
 * the name "kvasir". The file as it was is kept beside it, ending in .bak.
 */
public final class McpConnect {

    public static final String NAME = "kvasir";

    private McpConnect() {
    }

    /** Where Claude Code keeps its servers for the user: ~/.claude.json. */
    public static Path claudeCodeFile(Path home) {
        return home.resolve(".claude.json");
    }

    /** Where Claude Desktop keeps its configuration on this system. */
    public static Path claudeDesktopFile(Path home, String os, Map<String, String> env) {
        String system = os.toLowerCase(Locale.ROOT);
        if (system.contains("win")) {
            String appData = env.get("APPDATA");
            Path base = appData == null || appData.isBlank() ? home.resolve("AppData").resolve("Roaming") : Path.of(appData);
            return base.resolve("Claude").resolve("claude_desktop_config.json");
        }
        if (system.contains("mac")) {
            return home.resolve("Library").resolve("Application Support").resolve("Claude").resolve("claude_desktop_config.json");
        }
        String config = env.get("XDG_CONFIG_HOME");
        Path base = config == null || config.isBlank() ? home.resolve(".config") : Path.of(config);
        return base.resolve("Claude").resolve("claude_desktop_config.json");
    }

    public static Path claudeDesktopFile() {
        return claudeDesktopFile(Path.of(System.getProperty("user.home")), System.getProperty("os.name"), System.getenv());
    }

    /** Claude Code speaks HTTP: the address and the token as a header. */
    public static void connectClaudeCode(Path file, String url, String token) throws IOException {
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("type", "http");
        server.put("url", url);
        server.put("headers", Map.of("Authorization", "Bearer " + token));
        write(file, server);
    }

    /**
     * Claude Desktop starts local servers as programs: mcp-remote (by npx, which needs Node.js)
     * carries its messages to the address, with the token kept in an environment variable.
     */
    public static void connectClaudeDesktop(Path file, String url, String token) throws IOException {
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("command", "npx");
        server.put("args", List.of("-y", "mcp-remote", url, "--header", "Authorization:${SB_AUTH}"));
        server.put("env", Map.of("SB_AUTH", "Bearer " + token));
        write(file, server);
    }

    /**
     * Whether npx is on the PATH, which Claude Desktop needs to reach the server: without it the
     * entry would be written and Claude Desktop would fail to start it, without a word.
     */
    public static boolean hasNpx(String path, String os) {
        if (path == null || path.isBlank()) {
            return false;
        }
        boolean windows = os.toLowerCase(Locale.ROOT).contains("win");
        for (String folder : path.split(java.io.File.pathSeparator)) {
            if (folder.isBlank()) {
                continue;
            }
            for (String name : windows ? List.of("npx.cmd", "npx.exe", "npx") : List.of("npx")) {
                Path file = Path.of(folder, name);
                if (Files.isRegularFile(file) && (windows || Files.isExecutable(file))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean hasNpx() {
        return hasNpx(System.getenv("PATH"), System.getProperty("os.name"));
    }

    /** Whether the file already names this server. */
    public static boolean connected(Path file) {
        try {
            return servers(read(file)).containsKey(NAME);
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    /** Takes the server out of the file, as when the user turns it off for good. */
    public static void disconnect(Path file) throws IOException {
        if (!Files.exists(file)) {
            return;
        }
        Map<String, Object> config = read(file);
        Map<String, Object> servers = servers(config);
        if (servers.remove(NAME) != null) {
            config.put("mcpServers", servers);
            save(file, config);
        }
    }

    private static void write(Path file, Map<String, Object> server) throws IOException {
        Map<String, Object> config = read(file);
        Map<String, Object> servers = servers(config);
        // Connected under the app's old name: that entry gives way to this one.
        if (servers.get("secondbrain") instanceof Map<?, ?> before && String.valueOf(before).contains("127.0.0.1")) {
            servers.remove("secondbrain");
        }
        servers.put(NAME, server);
        config.put("mcpServers", servers);
        save(file, config);
    }

    private static Map<String, Object> read(Path file) throws IOException {
        if (!Files.exists(file)) {
            return new LinkedHashMap<>();
        }
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (text.isBlank()) {
            return new LinkedHashMap<>();
        }
        Object parsed;
        try {
            parsed = Json.parse(text);
        } catch (IllegalArgumentException e) {
            throw new IOException("O arquivo " + file + " não é um JSON válido; ficou como estava");
        }
        if (!(parsed instanceof Map<?, ?> map)) {
            throw new IOException("O arquivo " + file + " não é um objeto JSON; ficou como estava");
        }
        Map<String, Object> config = new LinkedHashMap<>();
        map.forEach((key, value) -> config.put(String.valueOf(key), value));
        return config;
    }

    private static Map<String, Object> servers(Map<String, Object> config) {
        Map<String, Object> servers = new LinkedHashMap<>();
        if (config.get("mcpServers") instanceof Map<?, ?> map) {
            map.forEach((key, value) -> servers.put(String.valueOf(key), value));
        }
        return servers;
    }

    private static void save(Path file, Map<String, Object> config) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        if (Files.exists(file)) {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        }
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, Json.write(config, true) + "\n", StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}

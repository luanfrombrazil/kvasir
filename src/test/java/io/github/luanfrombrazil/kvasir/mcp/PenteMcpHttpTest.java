package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.json.Json;
import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The MCP server over a real port of 127.0.0.1, with the token, on a vault of a temporary folder. */
class PenteMcpHttpTest {

    private static final String TOKEN = "segredo-de-teste";

    @TempDir
    Path root;

    private Vault vault;
    private Track seen;
    private Track hidden;
    private Card limits;
    private VaultAccess access;
    private McpServer server;
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<Deck> decks = new ArrayList<>();
    private int draftChanges;

    @BeforeEach
    void open() throws Exception {
        vault = Vault.open(root);
        seen = vault.createTrack("Cálculo");
        seen.setAiVisible(true);
        vault.saveTrack(seen);
        hidden = vault.createTrack("Diário pessoal");
        limits = vault.createCard(seen, null, "Limites");
        Files.writeString(vault.notePath(limits), io.github.luanfrombrazil.kvasir.note.NoteDocument
                .compose(seen.preamble(), "Limites", "\\begin{document}\nO limite de uma função.\n\\end{document}"));
        vault.createCard(hidden, null, "Segredo");
        access = new VaultAccess(vault, new VaultAccess.Host() {
            @Override
            public List<Deck> decks() {
                return decks;
            }

            @Override
            public Path libraryFolder() {
                return null;
            }

            @Override
            public List<LibraryItem> libraryItems() {
                return List.of();
            }

            @Override
            public Map<String, Object> reading() {
                return Map.of();
            }

            @Override
            public void draftChanged() {
                draftChanges++;
            }
        }, Runnable::run);
        server = new McpServer(new McpTools(access), TOKEN, "teste");
        server.start(0);
    }

    @AfterEach
    void close() throws Exception {
        server.close();
        vault.close();
    }

    private HttpResponse<String> post(String body, String token, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(server.url()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (origin != null) {
            request.header("Origin", origin);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(String method, Map<String, Object> params) throws Exception {
        String body = Json.write(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params));
        HttpResponse<String> response = post(body, TOKEN, null);
        return (Map<String, Object>) Json.parse(response.body());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> tool(String name, Map<String, Object> arguments) throws Exception {
        return (Map<String, Object>) call("tools/call", Map.of("name", name, "arguments", arguments)).get("result");
    }

    @SuppressWarnings("unchecked")
    private static String text(Map<String, Object> result) {
        return String.valueOf(((List<Map<String, Object>>) result.get("content")).getFirst().get("text"));
    }

    @Test
    void aRealClientOverHttp() throws Exception {
        Process client = new ProcessBuilder("python3", "/tmp/claude-1000/s/044485149695/scratchpad/mcpclient/client.py", server.url(), TOKEN,
                java.nio.file.Path.of("target", "pente-mcp-http.txt").toAbsolutePath().toString()).inheritIO().start();
        if (!client.waitFor(300, java.util.concurrent.TimeUnit.SECONDS)) {
            client.destroyForcibly();
        }
        // What the client changed, as files: the vault's folder after it.
        try (var files = java.nio.file.Files.walk(root)) {
            java.nio.file.Files.write(java.nio.file.Path.of("target", "pente-mcp-arquivos.txt"),
                    files.map(p -> root.relativize(p).toString()).sorted().toList());
        }
    }
}

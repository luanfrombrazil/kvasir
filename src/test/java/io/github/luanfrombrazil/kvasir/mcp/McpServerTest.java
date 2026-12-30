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
class McpServerTest {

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
    void refusesWithoutTheTokenOrFromAnotherSite() throws Exception {
        String ping = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}";
        assertEquals(401, post(ping, null, null).statusCode());
        assertEquals(401, post(ping, "outro", null).statusCode());
        assertEquals(403, post(ping, TOKEN, "https://exemplo.com").statusCode());
        assertEquals(200, post(ping, TOKEN, "http://localhost:3000").statusCode());
        HttpResponse<String> get = client.send(HttpRequest.newBuilder(URI.create(server.url()))
                .header("Authorization", "Bearer " + TOKEN).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(405, get.statusCode());
        assertEquals(202, post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", TOKEN, null).statusCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void speaksBothEras() throws Exception {
        Map<String, Object> init = (Map<String, Object>) call("initialize", Map.of("protocolVersion", "2025-06-18",
                "capabilities", Map.of(), "clientInfo", Map.of("name", "teste", "version", "1"))).get("result");
        assertEquals("2025-06-18", init.get("protocolVersion"));
        Map<String, Object> discover = (Map<String, Object>) call("server/discover",
                Map.of("_meta", Map.of("io.modelcontextprotocol/protocolVersion", "2026-07-28"))).get("result");
        assertTrue(((List<String>) discover.get("supportedVersions")).contains("2026-07-28"));
        assertEquals("complete", discover.get("resultType"));

        String unsupported = Json.write(Map.of("jsonrpc", "2.0", "id", 2, "method", "tools/list",
                "params", Map.of("_meta", Map.of("io.modelcontextprotocol/protocolVersion", "1999-01-01"))));
        HttpResponse<String> response = post(unsupported, TOKEN, null);
        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("-32022"), response.body());
    }

    @Test
    @SuppressWarnings("unchecked")
    void listsTheToolsAndSeesOnlyTheTracksAllowed() throws Exception {
        List<Map<String, Object>> tools = (List<Map<String, Object>>) ((Map<String, Object>) call("tools/list", Map.of())
                .get("result")).get("tools");
        List<Object> names = tools.stream().map(t -> t.get("name")).toList();
        assertTrue(names.containsAll(List.of("list_tracks", "get_card", "propose_topic", "propose_video", "compile_note", "get_highlights")), names.toString());

        String tracks = text(tool("list_tracks", Map.of()));
        assertTrue(tracks.contains("Cálculo"), tracks);
        assertFalse(tracks.contains("Diário"), tracks);

        String note = text(tool("read_note", Map.of("card_id", limits.id())));
        assertTrue(note.contains("O limite de uma função."), note);
        Map<String, Object> refused = tool("get_track", Map.of("track_id", hidden.id()));
        assertEquals(true, refused.get("isError"));

        String found = text(tool("search", Map.of("query", "limite função")));
        assertTrue(found.contains(limits.id()), found);
    }

    @Test
    @SuppressWarnings("unchecked")
    void offersTheThreeFixedRecipes() throws Exception {
        List<Map<String, Object>> prompts = (List<Map<String, Object>>) ((Map<String, Object>) call("prompts/list", Map.of())
                .get("result")).get("prompts");
        assertEquals(List.of("Mapear assunto em trilha", "Flashcards deste capítulo", "Replanejar pelos meus erros"),
                prompts.stream().map(p -> p.get("title")).toList());
        Map<String, Object> got = (Map<String, Object>) call("prompts/get", Map.of("name", "mapear-assunto",
                "arguments", Map.of("assunto", "Séries de Taylor"))).get("result");
        Map<String, Object> message = ((List<Map<String, Object>>) got.get("messages")).getFirst();
        assertEquals("user", message.get("role"));
        String text = String.valueOf(((Map<String, Object>) message.get("content")).get("text"));
        assertTrue(text.contains("Séries de Taylor") && !text.contains("Trilha que recebe") && !text.contains("{"), text);
        Map<String, Object> missing = call("prompts/get", Map.of("name", "replanejar-erros", "arguments", Map.of()));
        assertTrue(missing.containsKey("error"), missing.toString());
        Map<String, Object> init = (Map<String, Object>) call("initialize", Map.of("protocolVersion", "2025-06-18",
                "capabilities", Map.of(), "clientInfo", Map.of("name", "teste", "version", "1"))).get("result");
        assertTrue(((Map<String, Object>) init.get("capabilities")).containsKey("prompts"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void proposalsGoToTheDraftOnly() throws Exception {
        Map<String, Object> made = tool("propose_module", Map.of("track_id", seen.id(), "title", "Derivadas",
                "dependencies", List.of(limits.id()), "state", "Disponível"));
        assertEquals(false, made.get("isError"), text(made));
        Map<String, Object> structured = (Map<String, Object>) made.get("structuredContent");
        String reference = (String) structured.get("reference");
        assertTrue(reference.startsWith("draft:"));
        // Nothing in the vault yet.
        assertEquals(1, seen.cards().size());

        Map<String, Object> inner = tool("propose_topic", Map.of("track_id", seen.id(), "title", "Regra da cadeia",
                "parent_card_id", reference, "note", "A regra."));
        assertEquals(false, inner.get("isError"), text(inner));
        Map<String, Object> hiddenCard = tool("propose_topic", Map.of("track_id", hidden.id(), "title", "Não"));
        assertEquals(true, hiddenCard.get("isError"));

        String draft = text(tool("get_draft", Map.of()));
        assertTrue(draft.contains("Novo card: Derivadas"), draft);
        assertTrue(draftChanges >= 2);

        // Taking back the card takes the one inside it too.
        tool("withdraw_proposal", Map.of("change_id", reference.substring("draft:".length())));
        assertTrue(access.currentDraft().isEmpty());
        // Kept in the vault's data, so it outlives the app.
        tool("propose_delete_card", Map.of("card_id", limits.id()));
        Draft reread = Draft.of(vault.readData(VaultAccess.DRAFT_DATA));
        assertEquals(1, reread.changes().size());
        assertTrue(reread.changes().getFirst().deletion());
    }

    @Test
    @SuppressWarnings("unchecked")
    void eachTypeTakesOnlyTheFieldsItShows() throws Exception {
        Map<String, Object> video = tool("propose_video", Map.of("track_id", seen.id(),
                "video_url", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "tasks", List.of("Assistir")));
        assertEquals(true, video.get("isError"), text(video));
        assertTrue(text(video).contains("tasks"), text(video));
        Map<String, Object> notVideo = tool("propose_video", Map.of("track_id", seen.id(), "video_url", "https://example.com/x"));
        assertEquals(true, notVideo.get("isError"));
        Map<String, Object> lesson = tool("propose_video", Map.of("track_id", seen.id(),
                "video_url", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertEquals(false, lesson.get("isError"), text(lesson));
        Draft.Change made = access.currentDraft().changes().getLast();
        assertEquals("video", made.text("shape"));
        assertEquals(List.of("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), made.list("videos"));
        assertEquals(true, made.fields().get("videoTitle"));

        Map<String, Object> project = tool("propose_project", Map.of("track_id", seen.id(),
                "repository_url", "https://github.com/luanfrombrazil/kvasir/", "tasks", List.of("Ler o README")));
        assertEquals(false, project.get("isError"), text(project));
        Draft.Change repo = access.currentDraft().changes().getLast();
        assertEquals("kvasir", repo.text("title"));
        assertEquals("https://github.com/luanfrombrazil/kvasir", repo.text("repository"));
        assertEquals(true, tool("propose_project", Map.of("track_id", seen.id(), "repository_url", "https://github.com/luanfrombrazil/kvasir",
                "state", "Disponível")).get("isError"));

        Map<String, Object> topic = tool("propose_topic", Map.of("track_id", seen.id(), "title", "Derivadas",
                "bibliography", List.of(Map.of("title", "Cálculo, vol. 1", "author", "James Stewart", "main", true))));
        assertEquals(false, topic.get("isError"), text(topic));
        Map<String, Object> work = (Map<String, Object>) access.currentDraft().changes().getLast().list("bibliography").getFirst();
        assertEquals(ProposedCard.OUTSIDE + "Cálculo, vol. 1", work.get("key"));
        assertEquals(true, tool("propose_topic", Map.of("track_id", seen.id(), "title", "X",
                "parent_card_id", limits.id())).get("isError"));
        assertEquals(true, tool("propose_note_card", Map.of("track_id", seen.id(), "title", "Aviso", "note", "Prova",
                "color", "roxo")).get("isError"));
        assertEquals(true, tool("propose_card_change", Map.of("card_id", limits.id(),
                "add_videos", List.of("nada"))).get("isError"));
    }
}

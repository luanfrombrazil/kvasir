package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.project.GitHub;
import io.github.luanfrombrazil.kvasir.project.RepositoryFetcher;
import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Projeto (D-109): a card of a GitHub repository, whose data is fetched and kept in the card. */
class ProjectShapeTest {

    @TempDir
    Path root;

    private static RepositoryProperty.Repository sample(String url) {
        Map<String, Long> languages = new LinkedHashMap<>();
        languages.put("Java", 9100L);
        languages.put("CSS", 700L);
        languages.put("Shell", 200L);
        return new RepositoryProperty.Repository(url, "luanfrombrazil", "kvasir", "Notas em grafo.",
                List.of("javafx", "latex"), 3, 4, 1, languages, "a3f9c12", "ajusta física do grafo", "visual",
                "2026-12-07T10:00:00Z", "# Kvasir", "2026-12-07");
    }

    @Test
    void onlyLinksOfARepositoryOnGitHubAreTaken() {
        assertTrue(GitHub.isRepository("https://github.com/luanfrombrazil/kvasir"));
        assertTrue(GitHub.isRepository("github.com/luanfrombrazil/kvasir.git"));
        assertTrue(GitHub.isRepository("https://github.com/luanfrombrazil/kvasir/tree/visual"));
        assertFalse(GitHub.isRepository("https://github.com/luanfrombrazil"));
        assertFalse(GitHub.isRepository("https://gitlab.com/a/b"));
        assertFalse(GitHub.isRepository("https://youtu.be/abc"));
        assertEquals("https://github.com/luanfrombrazil/kvasir",
                GitHub.canonical("https://github.com/luanfrombrazil/kvasir.git"));
    }

    @Test
    void theRepositoryIsKeptInTheCard() {
        RepositoryProperty written = new RepositoryProperty(sample("https://github.com/luanfrombrazil/kvasir"));
        RepositoryProperty read = (RepositoryProperty) Properties.fromData(RepositoryProperty.KIND, written.toData())
                .orElseThrow();
        assertEquals(written.repository(), read.repository());
        RepositoryProperty link = new RepositoryProperty(new RepositoryProperty.Repository("https://github.com/a/b"));
        RepositoryProperty readLink = (RepositoryProperty) Properties.fromData(RepositoryProperty.KIND, link.toData())
                .orElseThrow();
        assertFalse(readLink.repository().known());
    }

    @Test
    void projetoOnlyForACardWithARepository() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card card = editor.createCard("Card", null);
            assertFalse(ShapeRules.allowed(card, CardShape.PROJECT));
            editor.put(card, PropertyKind.REPOSITORY, new io.github.luanfrombrazil.kvasir.property.RepositoryProperty(new io.github.luanfrombrazil.kvasir.property.RepositoryProperty.Repository(io.github.luanfrombrazil.kvasir.project.GitHub.canonical("https://github.com/luanfrombrazil/kvasir.git".strip()))));
            assertTrue(ShapeRules.allowed(card, CardShape.PROJECT));
            assertEquals("https://github.com/luanfrombrazil/kvasir",
                    card.property(RepositoryProperty.class).orElseThrow().repository().url());
            assertTrue(editor.learnRepository(card, sample("https://github.com/luanfrombrazil/kvasir")));
            assertFalse(editor.learnRepository(card, sample("https://github.com/someone/else")),
                    "the data of another repository is not taken");
            assertEquals("Projeto", MainView.NEW_HEADS.getLast().name());
        }
    }

    @Test
    void theCardShowsTheRepository() {
        Card card = new Card("c", "Card", null);
        card.properties().add(new RepositoryProperty(sample("https://github.com/luanfrombrazil/kvasir")));
        Look.Project look = ProjectLook.project(card, Instant.parse("2026-12-07T12:00:00Z"));
        assertEquals("luanfrombrazil", look.owner());
        assertEquals("kvasir", look.name());
        assertEquals("há 2 h", look.when());
        assertEquals(3, look.languages().size());
        assertEquals("Java", look.languages().getFirst().name());
        assertEquals(0.91, look.languages().getFirst().share(), 0.001);

        Card bare = new Card("b", "Card", null);
        bare.properties().add(new RepositoryProperty(new RepositoryProperty.Repository("https://github.com/a/repo")));
        Look.Project waiting = ProjectLook.project(bare, Instant.now());
        assertEquals("a", waiting.owner());
        assertEquals("repo", waiting.name());
        assertNull(waiting.when());
    }

    @Test
    void howLongAgo() {
        Instant now = Instant.parse("2026-12-07T12:00:00Z");
        assertEquals("há 5 min", ProjectLook.ago("2026-12-07T11:55:00Z", now));
        assertEquals("ontem", ProjectLook.ago("2026-12-06T10:00:00Z", now));
        assertEquals("há 3 dias", ProjectLook.ago("2026-12-04T10:00:00Z", now));
        assertNull(ProjectLook.ago("not a date", now));
    }

    @Test
    void theAnswersOfTheApiBecomeTheRepository() throws Exception {
        String repo = """
                {"name": "kvasir", "owner": {"login": "luanfrombrazil"}, "description": "Notas em grafo.",
                 "topics": ["javafx", "latex"], "stargazers_count": 3, "open_issues_count": 5, "default_branch": "dev"}
                """;
        String languages = """
                {"CSS": 700, "Java": 9100}
                """;
        String commits = """
                [{"sha": "a3f9c12b0000", "commit": {"message": "ajusta física do grafo\\n\\ncorpo",
                  "committer": {"date": "2026-12-07T10:00:00Z"}}}]
                """;
        var method = GitHub.class.getDeclaredMethod("fromApi", String.class, String.class, String.class, String.class,
                int.class, String.class, LocalDate.class);
        method.setAccessible(true);
        var found = (RepositoryProperty.Repository) method.invoke(null, "https://github.com/luanfrombrazil/kvasir",
                repo, languages, commits, 1, "# Kvasir", LocalDate.of(2026, 12, 7));
        assertEquals("luanfrombrazil", found.owner());
        assertEquals(4, found.issues(), "the open issues count the pull requests too");
        assertEquals(1, found.pulls());
        assertEquals("a3f9c12", found.commitSha());
        assertEquals("ajusta física do grafo", found.commitMessage());
        assertEquals(List.of("Java", "CSS"), List.copyOf(found.languages().keySet()));
        assertEquals("2026-12-07", found.fetched());

        RepositoryFetcher fetcher = new RepositoryFetcher((url, day) -> found, Runnable::run);
        assertEquals(Optional.of(found), fetcher.complete("https://github.com/luanfrombrazil/kvasir", LocalDate.of(2026, 12, 31)).get());
        RepositoryFetcher offline = new RepositoryFetcher((url, day) -> {
            throw new IOException("offline");
        }, Runnable::run);
        assertEquals(Optional.empty(), offline.complete("https://github.com/a/b", LocalDate.of(2026, 12, 31)).get());
    }
}

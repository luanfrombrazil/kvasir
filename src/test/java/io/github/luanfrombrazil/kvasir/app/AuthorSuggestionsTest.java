package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.Proposal;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.versions.VaultVersions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The suggestions of a track's author wait out of git and are drawn orange in the graph (G-4). */
class AuthorSuggestionsTest {

    @TempDir
    Path root;

    @Test
    void theyAreKeptAcceptedAndRefused() throws Exception {
        AuthorSuggestions store = new AuthorSuggestions(root.resolve("author"));
        Path track = Files.createDirectories(root.resolve("trilha"));
        Files.writeString(track.resolve("limites.md"), "minha");
        Map<String, String> files = new HashMap<>();
        files.put("limites.md", "do autor");
        files.put("velho.md", null);
        Files.writeString(track.resolve("velho.md"), "x");
        store.add("t1", List.of(new VaultVersions.Suggestion("c1", "c1", "Limites", files),
                new VaultVersions.Suggestion("c2", "c2", "Séries", Map.of("series.md", "s"))));
        assertEquals(2, store.of("t1").size());
        assertEquals("do autor", store.find("t1", "c1").files().get("limites.md"));

        store.accept("t1", "c1", track);
        assertEquals("do autor", Files.readString(track.resolve("limites.md")));
        assertFalse(Files.exists(track.resolve("velho.md")));
        store.remove("t1", "c2");
        assertTrue(store.of("t1").isEmpty());
        assertFalse(Files.exists(root.resolve("author").resolve("t1.yaml")));
    }

    @Test
    void aSuggestionIsAnOrangeGhostBesideItsCard() throws Exception {
        try (Vault vault = Vault.open(root.resolve("acervo"))) {
            Track track = vault.createTrack("Cálculo");
            Card limits = vault.createCard(track, null, "Limites");
            Card series = vault.createCard(track, null, "Séries");
            String yaml = Files.readString(vault.root().resolve(track.folder()).resolve(".properties/cards/" + limits.id() + ".yaml"))
                    .replace("Limites", "Limites do autor");
            List<VaultVersions.Suggestion> suggestions = List.of(
                    new VaultVersions.Suggestion(limits.id(), limits.id(), "Limites",
                            Map.of(".properties/cards/" + limits.id() + ".yaml", yaml)),
                    new VaultVersions.Suggestion(series.id(), series.id(), "Séries",
                            new HashMap<>(java.util.Collections.singletonMap(".properties/cards/" + series.id() + ".yaml", null))));
            TrackGraphBridge.View built = TrackGraphBridge.build(track, track.cards(), card -> "");
            Proposals.Overlay base = Proposals.overlay(built, track, null, track.cards(), null);
            Proposals.Overlay overlay = AuthorSuggestions.overlay(base, track, track.cards(), suggestions, card -> null,
                    TrackGraphBridge.Context.NONE);

            String ghost = AuthorSuggestions.node(limits.id());
            assertEquals("Limites do autor", overlay.view().cards().get(ghost).title());
            assertEquals(Palette.AUTHOR, overlay.view().cards().get(ghost).stateColor());
            assertTrue(overlay.marks().get(ghost).author());
            assertEquals(Proposal.Kind.CHANGE, overlay.marks().get(ghost).kind());
            assertEquals(Proposal.Kind.DELETE, overlay.marks().get(series.id()).kind());
            assertEquals(Palette.AUTHOR, overlay.marks().get(series.id()).color());
            // A card never dragged: its ghost stands to the right of where the graph has it now.
            Proposals.Overlay placed = AuthorSuggestions.overlay(base, track, track.cards(), suggestions, card -> null,
                    TrackGraphBridge.Context.NONE, id -> id.equals(limits.id()) ? new double[]{100, 50} : null);
            var node = placed.view().graph().nodes().stream().filter(n -> n.id().equals(ghost)).findFirst().orElseThrow();
            assertEquals(100 + io.github.luanfrombrazil.kvasir.graph.Node.WIDTH + 40, node.fixed().x(), 1e-9);
            assertEquals(50, node.fixed().y(), 1e-9);
        }
    }
}

package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.track.StateOption.Category;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ordenar and Exibir of a track in the explorer: the order of the graph, and the states left out. */
class ExplorerOrderTest {

    @TempDir
    Path root;

    @Test
    void sortedCardsFollowTheGraphWithTheBlockedOnesLast() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Matemática");
            LevelEditor editor = new LevelEditor(vault, track);
            Card limits = editor.createCard("Limites", null);
            Card derivatives = editor.createCard("Derivadas", null);
            Card integrals = editor.createCard("Integrais", null);
            Card algebra = editor.createCard("Álgebra", null);
            Card series = editor.createCard("Séries", null);
            editor.connect(limits.id(), derivatives.id());
            editor.connect(derivatives.id(), integrals.id());
            editor.connect(integrals.id(), series.id());
            editor.setState(limits, track.firstOption(Category.DONE).orElseThrow().id());

            List<String> order = ExplorerOrder.inGraphOrder(track, List.of(series, integrals, algebra, derivatives, limits))
                    .stream().map(Card::title).toList();

            assertEquals(Category.BLOCKED, ExplorerOrder.category(track, integrals));
            assertEquals(List.of("Álgebra", "Limites", "Derivadas", "Integrais", "Séries"), order);

            List<Card> level = List.of(series, integrals, algebra, derivatives, limits);
            assertEquals(List.of(series, integrals, algebra, derivatives, limits), ExplorerOrder.ordered(track, level),
                    "with no order chosen the cards stay as they are");
            ExplorerOrder.setSort(track, ExplorerOrder.Sort.NAME);
            assertEquals(List.of("Álgebra", "Derivadas", "Integrais", "Limites", "Séries"),
                    ExplorerOrder.ordered(track, level).stream().map(Card::title).toList());
            ExplorerOrder.setSort(track, ExplorerOrder.Sort.STATE);
            assertEquals(List.of("Álgebra", "Derivadas", "Limites", "Integrais", "Séries"),
                    ExplorerOrder.ordered(track, level).stream().map(Card::title).toList(),
                    "what can be done, then done, then blocked");
            ExplorerOrder.setSort(track, ExplorerOrder.Sort.RECENT);
            java.nio.file.Files.setLastModifiedTime(vault.notePath(integrals),
                    java.nio.file.attribute.FileTime.from(java.time.Instant.now().plusSeconds(3600)));
            assertEquals("Integrais", ExplorerOrder.ordered(track, level, vault::modified).getFirst().title(),
                    "the card changed last comes first");
        }
    }

    @Test
    void theChoicesAreKeptInTheTrackAndHideTheirStates() throws Exception {
        String done;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Matemática");
            LevelEditor editor = new LevelEditor(vault, track);
            Card limits = editor.createCard("Limites", null);
            Card derivatives = editor.createCard("Derivadas", null);
            editor.connect(limits.id(), derivatives.id());
            done = limits.id();
            ExplorerOrder.setSorted(track, true);
            ExplorerOrder.setHidden(track, Category.BLOCKED, true);
            vault.saveTrack(track);
            assertTrue(ExplorerOrder.shown(track, limits));
            assertFalse(ExplorerOrder.shown(track, derivatives));
        }
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            assertTrue(ExplorerOrder.sorted(track));
            assertEquals(Set.of(Category.BLOCKED), ExplorerOrder.hidden(track));
            ExplorerOrder.setSorted(track, false);
            ExplorerOrder.setHidden(track, Category.BLOCKED, false);
            assertFalse(track.views().containsKey(ExplorerOrder.KEY));
            assertTrue(track.cards().stream().anyMatch(c -> c.id().equals(done)));
        }
    }
}

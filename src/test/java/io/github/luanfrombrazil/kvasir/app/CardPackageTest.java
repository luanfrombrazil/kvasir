package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.track.Connections;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.CardPackage;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exportar cards and Importar cards: a Módulo goes with its inner graph to another person's track (G-6). */
class CardPackageTest {

    @TempDir
    Path temp;

    @Test
    void aModuleGoesWithItsInnerGraphAndComesBackWithNewIds() throws Exception {
        Path zip = temp.resolve("calculo.zip");
        String moduleId;
        try (Vault mine = Vault.open(temp.resolve("meu"))) {
            Track track = mine.createTrack("Matemática");
            Card module = mine.createCard(track, null, "Cálculo I");
            module.setShape(CardShape.CONTAINER);
            Card limits = mine.createCard(track, module, "Limites");
            Card derivatives = mine.createCard(track, module, "Derivadas");
            derivatives.properties().add(new TasksProperty());
            derivatives.property(TasksProperty.class).orElseThrow().add("Lista 1");
            Connections.connect(module.innerCards(), limits, derivatives);
            mine.saveCard(track, derivatives, module);
            mine.saveCard(track, module, null);
            Files.writeString(mine.notePath(limits), io.github.luanfrombrazil.kvasir.note.NoteDocument.compose(
                    track.preamble(), "Limites", "\\begin{document}\nÉpsilon e delta\n\\end{document}"), StandardCharsets.UTF_8);
            Card outside = mine.createCard(track, null, "Fora");
            Connections.connect(track.cards(), outside, module);
            moduleId = module.id();
            CardPackage.export(mine, List.of(module), zip);
        }
        List<CardPackage.Entry> entries = CardPackage.read(zip);
        assertEquals(1, entries.size());
        assertEquals(3, entries.getFirst().count());
        assertTrue(entries.getFirst().dependencies().isEmpty(), "an arrow from a card left behind does not go");

        try (Vault theirs = Vault.open(temp.resolve("outro"))) {
            Track track = theirs.createTrack("Engenharia");
            LevelEditor editor = new LevelEditor(theirs, track);
            List<Card> made = editor.importCards(entries);
            assertEquals(1, made.size());
            Card module = made.getFirst();
            assertNotEquals(moduleId, module.id());
            assertEquals(CardShape.CONTAINER, module.shape());
            assertEquals(List.of("Limites", "Derivadas"), module.innerCards().stream().map(Card::title).toList());
            Card limits = module.innerCards().get(0);
            Card derivatives = module.innerCards().get(1);
            assertEquals(java.util.Set.of(limits.id()), derivatives.dependencies());
            assertEquals("Lista 1", derivatives.property(TasksProperty.class).orElseThrow().tasks().getFirst().text());
            assertTrue(Files.readString(theirs.notePath(limits)).contains("Épsilon e delta"));
            String state = limits.property(StateProperty.class).orElseThrow().optionId();
            assertTrue(track.states().stream().anyMatch(o -> o.id().equals(state)));

            assertTrue(editor.undo());
            assertTrue(track.cards().isEmpty());
        }
        try (Vault again = Vault.open(temp.resolve("outro"))) {
            assertTrue(again.tracks().getFirst().cards().isEmpty(), "undone, nothing stays on disk");
        }
    }
}

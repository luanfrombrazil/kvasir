package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Duplicar, Recortar e Colar and Agrupar num Módulo novo, from the right-click menus. */
class CardMovesTest {

    @TempDir
    Path root;

    @Test
    void aCopyKeepsTheNoteButNotTheConnections() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card limits = editor.createCard("Limites", null);
            Card derivatives = editor.createCard("Derivadas", null);
            editor.connect(limits.id(), derivatives.id());
            editor.setShape(derivatives, CardShape.NOTE);
            Files.writeString(vault.notePath(derivatives), io.github.luanfrombrazil.kvasir.note.NoteDocument.compose(
                    track.preamble(), "Derivadas", "\\begin{document}\nA taxa de variação.\n\\end{document}"));
            Card copy = editor.duplicate(derivatives);
            assertEquals("Derivadas (cópia)", copy.title());
            assertEquals(CardShape.NOTE, copy.shape());
            assertTrue(copy.dependencies().isEmpty());
            assertTrue(Files.readString(vault.notePath(copy)).contains("A taxa de variação."));
            assertTrue(Files.readString(vault.notePath(copy)).contains("\\title{Derivadas (cópia)}"));
        }
    }

    @Test
    void aMarkdownCardIsCopiedAsMarkdown() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card limits = vault.createCard(track, null, "Limites", io.github.luanfrombrazil.kvasir.note.NoteFormat.MD);
            String text = "# Limites\n\nUm **limite** é para onde a função vai.\n";
            Files.writeString(vault.notePath(limits), text);
            Card copy = editor.duplicate(limits);
            assertTrue(copy.notePath().endsWith(".md"), "the copy of a Markdown note is " + copy.notePath());
            assertEquals(text, Files.readString(vault.notePath(copy)));
        }
    }

    @Test
    void undoingAMoveToAnotherTrackPutsTheCardBackInItsModulo() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Track other = vault.createTrack("Física");
            LevelEditor editor = new LevelEditor(vault, track);
            Card module = editor.createCard("Derivadas", null);
            editor.open(module);
            Card inside = editor.createCard("Regra da cadeia", null);
            String notePath = inside.notePath();
            Files.writeString(vault.notePath(inside), "a nota");
            // A card of the same name at the root of the track, where the note went back before.
            editor.open(null);
            editor.createCard("Regra da cadeia", null);
            editor.open(module);
            assertTrue(editor.moveToTrack(module, inside, other));
            assertTrue(editor.undo());
            assertEquals(List.of(inside), module.innerCards());
            assertEquals(notePath, inside.notePath(), "the note did not go back to the folder of the Módulo, by its name");
            assertEquals("a nota", Files.readString(vault.notePath(inside)));
        }
    }

    @Test
    void aCardCutGoesIntoAnotherCardAndBack() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card a = editor.createCard("A", null);
            Card b = editor.createCard("B", null);
            Card c = editor.createCard("C", null);
            editor.connect(a.id(), b.id());
            editor.connect(b.id(), c.id());
            Card module = editor.createCard("Módulo", null);
            assertTrue(editor.moveToLevel(b, module));
            assertEquals(List.of(b), module.innerCards());
            assertFalse(track.cards().contains(b));
            // The chain is relinked: A comes before C now.
            assertEquals(Set.of(a.id()), c.dependencies());
            assertTrue(b.notePath().startsWith(module.notePath().replaceFirst("\\.tex$", "") + "/"));
            assertTrue(Files.exists(vault.notePath(b)));
            editor.undo();
            assertTrue(track.cards().contains(b));
            assertTrue(module.innerCards().isEmpty());
            assertEquals(Set.of(b.id()), c.dependencies());
            assertTrue(Files.exists(vault.notePath(b)));
        }
    }

    @Test
    void groupingMakesAModuleThatTakesTheOutsideConnections() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card before = editor.createCard("Antes", null);
            Card x = editor.createCard("X", null);
            Card y = editor.createCard("Y", null);
            Card after = editor.createCard("Depois", null);
            editor.connect(before.id(), x.id());
            editor.connect(x.id(), y.id());
            editor.connect(y.id(), after.id());
            Card module = editor.groupIntoModule(List.of(x, y));
            assertEquals(CardShape.CONTAINER, module.shape());
            assertEquals(List.of(x, y), module.innerCards());
            assertEquals(Set.of(before.id()), module.dependencies());
            assertEquals(Set.of(module.id()), after.dependencies());
            assertEquals(Set.of(x.id()), y.dependencies());
            assertTrue(x.dependencies().isEmpty());
            assertEquals(3, track.cards().size());
            editor.undo();
            assertEquals(4, track.cards().size());
            assertEquals(Set.of(before.id()), x.dependencies());
            assertEquals(Set.of(y.id()), after.dependencies());
            assertNull(track.cards().stream().filter(c -> c.id().equals(module.id())).findFirst().orElse(null));
        }
    }

    @Test
    void aCardWithAnInnerGraphStaysAModuleWhateverItsType() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card outer = editor.createCard("Fora", null);
            editor.open(outer);
            editor.createCard("Dentro", null);
            editor.open(null);
            editor.setShape(outer, CardShape.CONTAINER);
            editor.setShape(outer, CardShape.TASK);
            assertEquals(CardShape.CONTAINER, outer.shape());
        }
    }

    @Test
    void aMoveRefusedByTheDiskLeavesTheConnections() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Track other = vault.createTrack("Física");
            LevelEditor editor = new LevelEditor(vault, track);
            Card limits = editor.createCard("Limites", null);
            Card derivatives = editor.createCard("Derivadas", null);
            Card integrals = editor.createCard("Integrais", null);
            derivatives.dependencies().add(limits.id());
            integrals.dependencies().add(derivatives.id());
            vault.saveCards(track, List.of(derivatives, integrals));
            // The folder of the other track is a file now: the note cannot go there.
            Path folder = root.resolve(other.folder());
            Path aside = root.resolve("fora");
            Files.move(folder, aside);
            Files.writeString(folder, "");
            try {
                editor.moveToTrack(null, derivatives, other);
            } catch (java.io.IOException refused) {
                // what the user sees as the error
            }
            assertEquals(java.util.Set.of(limits.id()), java.util.Set.copyOf(derivatives.dependencies()), "the card lost its prerequisite");
            assertEquals(java.util.Set.of(derivatives.id()), java.util.Set.copyOf(integrals.dependencies()), "the chain was relinked for a move that did not happen");
            Files.delete(folder);
            Files.move(aside, folder);
        }
    }
}

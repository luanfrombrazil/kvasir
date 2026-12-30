package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VaultTest {

    @TempDir
    Path root;

    @Test
    void slugRemovesAccentsAndKeepsFileNamesSafe() {
        assertEquals("calculo-ii", Slug.of("Cálculo II"));
        assertEquals("calculo-i-limites", Slug.of("Cálculo I: limites"));
        assertEquals("con-nota", Slug.of("CON"));
        assertEquals("nota", Slug.of("???"));
        assertEquals("a-3", Slug.unique("A", Set.of("a", "a-2")::contains));
    }

    @Test
    void everythingSurvivesClosingAndOpeningAgain() throws IOException {
        String firstId;
        String secondId;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            Card first = vault.createCard(track, null, "Cálculo I");
            Card second = vault.createCard(track, null, "Cálculo II");
            second.dependencies().add(first.id());
            second.setFixedPoint(new double[]{10.5, -3});
            second.properties().add(new TasksProperty());
            second.property(TasksProperty.class).orElseThrow().tasks().add(new TasksProperty.Task("Lista 1", true));
            vault.saveCard(track, second, null);
            firstId = first.id();
            secondId = second.id();
        }

        try (Vault vault = Vault.open(root)) {
            assertEquals(1, vault.tracks().size());
            Track track = vault.tracks().getFirst();
            assertEquals("Engenharia de Computação", track.name());
            assertEquals(4, track.states().size());
            assertEquals(2, track.cards().size());
            Card second = track.cards().stream().filter(c -> c.id().equals(secondId)).findFirst().orElseThrow();
            assertEquals("Cálculo II", second.title());
            assertEquals(Set.of(firstId), second.dependencies());
            assertArrayEquals(new double[]{10.5, -3}, second.fixedPoint());
            assertEquals("available", second.property(StateProperty.class).orElseThrow().optionId());
            assertEquals(1, second.property(TasksProperty.class).orElseThrow().doneCount());
        }
    }

    @Test
    void notesAreSluggedFilesAndInnerCardsLiveInTheCardFolder() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia");
            Card parent = vault.createCard(track, null, "Cálculo II");
            Card repeated = vault.createCard(track, null, "Cálculo II");
            Card inner = vault.createCard(track, parent, "Limites");
            assertEquals("engenharia/calculo-ii.tex", parent.notePath());
            assertEquals("engenharia/calculo-ii-2.tex", repeated.notePath());
            assertEquals("engenharia/calculo-ii/limites.tex", inner.notePath());
            assertTrue(Files.exists(root.resolve(inner.notePath())));
        }
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            assertEquals(2, track.cards().size());
            assertEquals(1, track.cards().stream().mapToInt(c -> c.innerCards().size()).sum());
        }
    }

    @Test
    void anEmptyNoteReceivesTheStartingTextButAWrittenOneIsKept() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("T");
            Card card = vault.createCard(track, null, "C");
            Path note = vault.notePath(card);
            Files.writeString(note, "");
            vault.fillIfEmpty(track, card);
            assertTrue(Files.readString(note).contains("documentclass"));
            Files.writeString(note, "meu texto");
            vault.fillIfEmpty(track, card);
            assertEquals("meu texto", Files.readString(note));
        }
    }

    @Test
    void savingAgainDoesNotLeaveTemporaryFiles() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("T");
            Card card = vault.createCard(track, null, "C");
            vault.saveCard(track, card, null);
            try (var files = Files.list(root.resolve(track.folder()).resolve(".properties/cards"))) {
                assertFalse(files.anyMatch(f -> f.toString().endsWith(".tmp")));
            }
        }
    }

    @Test
    void aVaultCanOnlyBeOpenOnce() throws IOException {
        try (Vault vault = Vault.open(root)) {
            assertThrows(VaultInUseException.class, () -> Vault.open(root));
        }
    }

    @Test
    void filesInsideTheTracksMoveToTheLibraryAndKeepTheirLinks() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Cálculo II");
            Path cardFolder = Files.createDirectories(root.resolve(track.folder()).resolve("calculo-ii"));
            Path picture = Files.writeString(cardFolder.resolve("sela.png"), "png");
            // A file moved into the vault before D-96, with its record, and one put there by hand.
            var element = new FileElement("f1", "sela.png", root.relativize(picture).toString().replace('\\', '/'),
                    true, null, null, null);
            vault.saveElement(element);
            Path loose = Files.writeString(root.resolve(track.folder()).resolve("livro.epub"), "epub");
            Path exported = Files.writeString(vault.notePath(card).resolveSibling("calculo-ii.pdf"), "pdf");
            Files.writeString(vault.notePath(card), "\\includegraphics{calculo-ii/sela.png}\n");
            // A figure of a note, put there by hand, and the files of a hidden folder stay where they are.
            Path figure = Files.writeString(cardFolder.resolve("grafico.png"), "png");
            Path hiddenFile = Files.writeString(Files.createDirectories(root.resolve(track.folder()).resolve(".git")).resolve("pack.pdf"), "x");

            // A book left loose in .kvasir/ itself goes in too.
            Path besideLibrary = Files.writeString(root.resolve(".kvasir/Sal.epub"), "epub");

            assertEquals(3, vault.moveFilesToLibrary());
            assertFalse(Files.exists(besideLibrary));
            assertTrue(Files.exists(root.resolve(".kvasir/library/Sal.epub")));
            assertTrue(Files.exists(figure));
            assertTrue(Files.exists(hiddenFile));

            Path library = root.resolve(".kvasir/library");
            assertTrue(Files.exists(library.resolve("sela.png")));
            assertTrue(Files.exists(library.resolve("livro.epub")));
            assertFalse(Files.exists(picture));
            assertFalse(Files.exists(loose));
            assertTrue(Files.exists(exported), "an exported note stays beside its note");
            assertEquals(library.resolve("sela.png"), vault.location(vault.elements().get("f1")));
            String note = Files.readString(vault.notePath(card));
            assertTrue(note.contains(".kvasir/library/sela.png"), note);
            assertEquals(0, vault.moveFilesToLibrary());
        }
    }

    @Test
    void eachTrackKeepsItsOwnDisplay() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track computing = vault.createTrack("Computação");
            vault.createTrack("Francês");
            computing.setDisplay(Track.Display.NONE.withLayout("Dependência").withLinks(false));
            vault.saveTrack(computing);
        }
        try (Vault vault = Vault.open(root)) {
            Track computing = vault.tracks().stream().filter(t -> t.name().equals("Computação")).findFirst().orElseThrow();
            Track french = vault.tracks().stream().filter(t -> t.name().equals("Francês")).findFirst().orElseThrow();
            assertEquals(new Track.Display("Dependência", null, null, false), computing.display());
            assertEquals(Track.Display.NONE, french.display());
        }
    }

    @Test
    void aDeletedTrackLeavesNoRecordBehind() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track gone = vault.createTrack("Rascunhos");
            Track kept = vault.createTrack("Cálculo");
            Card outer = vault.createCard(gone, null, "Fora");
            vault.createCard(gone, outer, "Dentro");
            vault.createCard(kept, null, "Limites");
            // The folder itself would go to the system trash; here it is removed first.
            try (var files = Files.walk(root.resolve(gone.folder()))) {
                for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
            vault.deleteTrack(gone);
            assertEquals(1, vault.tracks().size());
        }
        try (Vault vault = Vault.open(root)) {
            assertEquals(1, vault.tracks().size());
            assertEquals("Cálculo", vault.tracks().getFirst().name());
            try (var cards = Files.list(root.resolve(vault.tracks().getFirst().folder()).resolve(".properties/cards"))) {
                assertEquals(1, cards.count());
            }
        }
    }

    @Test
    void aNoteOfTheReaderBecomesANotaNamedByItsId() throws IOException {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Literatura");
            Card module = vault.createCard(track, null, "Tradução");
            module.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER);
            Card note = vault.createBookNote(track, module, "nota-abc123", "Ler 50% no original",
                    "que o autor considera\n muito superiores", "Sobre a literatura");
            assertEquals(io.github.luanfrombrazil.kvasir.card.CardShape.NOTE, note.shape());
            assertEquals("Ler 50% no original", note.title());
            assertTrue(module.innerCards().contains(note));
            assertTrue(note.notePath().endsWith("/nota-abc123.tex"), note.notePath());
            String tex = Files.readString(vault.notePath(note));
            assertTrue(tex.contains("Ler 50\\% no original"), tex);
            assertTrue(tex.contains("\\begin{quote}\nque o autor considera muito superiores (Sobre a literatura)"), tex);
        }
    }
}

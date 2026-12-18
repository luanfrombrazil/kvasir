package io.github.luanfrombrazil.secondbrain.vault;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.note.NoteFormat;
import io.github.luanfrombrazil.secondbrain.track.Track;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cards with a .md note: made with the default format, renamed and moved keeping it. */
class MarkdownNoteTest {

    @TempDir
    Path root;

    @AfterEach
    void backToTex() {
        NoteFormat.setPreferred(NoteFormat.TEX);
    }

    @Test
    void theDefaultFormatMakesTheNote() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            NoteFormat.setPreferred(NoteFormat.MD);
            Card limits = vault.createCard(track, null, "Limites");
            assertTrue(limits.notePath().endsWith("limites.md"), limits.notePath());
            assertEquals("", Files.readString(vault.notePath(limits)));
            assertEquals("limites", Vault.baseName(limits));
            assertTrue(vault.pdfPath(limits).toString().endsWith("limites.pdf"));

            // A .tex with the same name is taken: the new .md gets another.
            NoteFormat.setPreferred(NoteFormat.TEX);
            Card tex = vault.createCard(track, null, "Limites");
            assertFalse(Vault.baseName(tex).equals("limites"), tex.notePath());
            Card md = vault.createCard(track, null, "Derivadas", NoteFormat.MD);
            assertTrue(md.notePath().endsWith(".md"));
        }
    }

    @Test
    void eachTrackHasItsOwnFormat() throws Exception {
        Path folder;
        try (Vault vault = Vault.open(root)) {
            Track notes = vault.createTrack("Leituras");
            Track math = vault.createTrack("Cálculo");
            notes.setNoteFormat("md");
            vault.saveTrack(notes);
            assertTrue(vault.createCard(notes, null, "Resumo").notePath().endsWith(".md"));
            assertTrue(vault.createCard(math, null, "Limites").notePath().endsWith(".tex"));
            folder = vault.root();
        }
        try (Vault again = Vault.open(folder)) {
            Track notes = again.tracks().stream().filter(t -> t.name().equals("Leituras")).findFirst().orElseThrow();
            assertEquals("md", notes.noteFormat());
            assertEquals(NoteFormat.MD, Vault.noteFormat(notes));
        }
    }

    @Test
    void renamingAndMovingKeepTheFormat() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Track other = vault.createTrack("Física");
            Card card = vault.createCard(track, null, "Limites", NoteFormat.MD);
            Files.writeString(vault.notePath(card), "# Ideia\n\ntexto");
            vault.renameNote(track, card, "limites-laterais");
            assertTrue(card.notePath().endsWith("limites-laterais.md"), card.notePath());
            assertTrue(Files.exists(vault.notePath(card)));
            vault.moveCard(track, null, card, other, null);
            assertTrue(card.notePath().endsWith(".md"), card.notePath());
            assertEquals("# Ideia\n\ntexto", Files.readString(vault.notePath(card)));
        }
        try (Vault vault = Vault.open(root)) {
            Card card = vault.tracks().stream().filter(t -> t.name().equals("Física")).findFirst().orElseThrow()
                    .cards().getFirst();
            assertTrue(card.notePath().endsWith("limites-laterais.md"), card.notePath());
        }
    }
}

package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.app.LevelEditor;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InboxAndDiaryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 22, 15);

    @TempDir
    Path root;

    @Test
    void aCapturedTextWaitsInTheInboxAndGoesToATrack() throws Exception {
        String id;
        try (Vault vault = Vault.open(root)) {
            Card card = vault.capture("  Juros de 5% & taxas\nVer R$ 20 em a_b  ", NOW);
            id = card.id();
            assertEquals("Juros de 5% & taxas", card.title());
            assertEquals("Caixa de entrada/juros-de-5-taxas.tex", card.notePath());
            String note = Files.readString(vault.notePath(card));
            assertTrue(note.contains("\\title{Juros de 5\\% \\& taxas}"), note);
            assertTrue(note.contains("Juros de 5\\% \\& taxas\nVer R\\$ 20 em a\\_b"), note);
            assertTrue(card.properties().isEmpty());
        }
        try (Vault vault = Vault.open(root)) {
            assertTrue(vault.tracks().isEmpty());
            Card card = vault.inbox().cards().getFirst();
            assertEquals(id, card.id());
            assertEquals(NOW, card.captured());
            Track track = vault.createTrack("Finanças");
            assertTrue(new LevelEditor(vault, vault.inbox()).moveToTrack(null, card, track));
            assertTrue(vault.inbox().cards().isEmpty());
            assertEquals("available", card.property(StateProperty.class).orElseThrow().optionId());
            assertEquals("financas/juros-de-5-taxas.tex", card.notePath());
        }
    }

    @Test
    void aLongFirstLineIsCutAtAWord() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Card card = vault.capture("A derivada direcional é o produto escalar do gradiente pelo vetor unitário da direção.", NOW);
            assertEquals("A derivada direcional é o produto escalar do gradiente pelo…", card.title());
        }
    }

    @Test
    void theDiaryHasOneNotePerDay() throws Exception {
        LocalDate day = NOW.toLocalDate();
        try (Vault vault = Vault.open(root)) {
            Card note = vault.diaryNote(day);
            assertEquals("diario/2026-12-03.tex", note.notePath());
            assertEquals("3 de dezembro de 2026", note.title());
            assertSame(note, vault.diaryNote(day));
            assertEquals("Diário", vault.tracks().getFirst().name());
        }
        try (Vault vault = Vault.open(root)) {
            vault.diaryNote(day);
            vault.diaryNote(day.plusDays(1));
            assertEquals(1, vault.tracks().size());
            assertEquals(2, vault.tracks().getFirst().cards().size());
        }
    }
}

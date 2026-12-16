package io.github.luanfrombrazil.secondbrain.card;

import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CardShapeTest {

    @TempDir
    Path root;

    @Test
    void tapesFollowTheirChances() {
        Random random = new Random(7);
        Map<NoteTape, Integer> counts = new EnumMap<>(NoteTape.class);
        int draws = 100_000;
        for (int i = 0; i < draws; i++) {
            counts.merge(NoteTape.draw(random), 1, Integer::sum);
        }
        assertEquals(0.50, counts.get(NoteTape.CENTER) / (double) draws, 0.01);
        assertEquals(0.244, counts.get(NoteTape.OFFSET) / (double) draws, 0.01);
        assertEquals(0.183, counts.get(NoteTape.TWO_CORNERS) / (double) draws, 0.01);
        assertEquals(0.073, counts.get(NoteTape.ONE_CORNER) / (double) draws, 0.01);
    }

    @Test
    void tapeAngleStaysSmall() {
        Random random = new Random(3);
        for (int i = 0; i < 1000; i++) {
            assertTrue(Math.abs(NoteTape.drawAngle(random)) <= NoteTape.MAX_ANGLE);
        }
    }

    @Test
    void aCardWithoutStoredTapeAlwaysGetsTheSameOne() {
        assertEquals(NoteTape.forId("abc"), new Card("abc", "A", "a.tex").tape());
        assertEquals(NoteTape.forId("abc"), NoteTape.forId("abc"));
    }

    @Test
    void missingOrUnknownShapeIsATopic() {
        assertEquals(CardShape.TOPIC, CardShape.fromKey(null));
        assertEquals(CardShape.TOPIC, CardShape.fromKey("balão"));
        assertEquals(CardShape.CONTAINER, CardShape.fromKey("container"));
        assertEquals(CardShape.TOPIC, new CardType("t", "Tipo", "", List.of()).shape());
        assertNull(NoteColor.fromKey("vermelho"));
    }

    @Test
    void shapeColorAndTapeSurviveClosingAndOpening() throws IOException {
        String cardId;
        NoteTape tape;
        double angle;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Leituras");
            track.types().add(new CardType("note", "Nota", "", List.of(), CardShape.NOTE));
            vault.saveTrack(track);
            Card card = vault.createCard(track, null, "Ideia solta");
            assertTrue(card.hasStoredTape());
            card.setTypeId("note");
            card.setNoteColor(NoteColor.PINK);
            vault.saveCard(track, card, null);
            cardId = card.id();
            tape = card.tape();
            angle = card.tapeAngle();
        }
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            assertEquals(CardShape.NOTE, track.types().getFirst().shape());
            Card card = track.cards().stream().filter(c -> c.id().equals(cardId)).findFirst().orElseThrow();
            assertEquals(NoteColor.PINK, card.noteColor());
            assertEquals(tape, card.tape());
            assertEquals(angle, card.tapeAngle());
        }
        String yaml;
        try (var files = Files.walk(root)) {
            yaml = files.filter(p -> p.toString().endsWith(".yaml")).map(p -> {
                try {
                    return Files.readString(p);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }).reduce("", String::concat);
        }
        assertTrue(yaml.contains("shape: note"));
        assertTrue(yaml.contains("noteColor: pink"));
        assertTrue(yaml.contains("tape: " + tape.key()));
    }
}

package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ShapePaintersTest {

    @Test
    void thePlainCardHasNoPainterAndEveryOtherShapeHasOne() {
        assertNull(ShapePainters.of(Look.TOPIC));
        assertNotNull(ShapePainters.of(new Look.Container(List.of(), 0, 0)));
        assertNotNull(ShapePainters.of(new Look.Task(null, false)));
        assertNotNull(ShapePainters.of(new Look.Note(null, Look.Tape.CENTER, 0)));
        assertNotNull(ShapePainters.of(new Look.Deck(1, 2, 3)));
        assertNotNull(ShapePainters.of(new Look.Flashcard("Baralho", Color.RED, "?", "!", 3)));
        assertNotNull(ShapePainters.of(new Look.File("pdf", null)));
    }

    @Test
    void aFileWithoutLookGetsItsExtension() {
        CardData file = new CardData("f", "Artigo.PDF", Color.GRAY, 0, 0, List.of(), List.of(), false, false, false,
                true);
        assertEquals("pdf", assertInstanceOf(Look.File.class, file.look()).extension());
        assertEquals(Look.TOPIC, new CardData("c", "Card", Color.GRAY, 0, 0, List.of(), List.of(), false, false,
                false, false).look());
    }

    @Test
    void countdownSpeaksInDays() {
        LocalDate today = LocalDate.of(2026, 11, 28);
        assertEquals("hoje", TaskPainter.countdown(today, today));
        assertEquals("amanhã", TaskPainter.countdown(today.plusDays(1), today));
        assertEquals("em 4 dias", TaskPainter.countdown(today.plusDays(4), today));
        assertEquals("ontem", TaskPainter.countdown(today.minusDays(1), today));
        assertEquals("há 3 dias", TaskPainter.countdown(today.minusDays(3), today));
    }
}

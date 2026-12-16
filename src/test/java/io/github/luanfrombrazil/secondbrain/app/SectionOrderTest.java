package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.CardShape;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The card editor shows first what the card's shape is about. */
class SectionOrderTest {

    @Test
    void eachShapeHasItsPropertyFirst() {
        assertEquals("videos", CardEditorPane.sectionOrder(CardShape.VIDEO).getFirst());
        assertEquals("repository", CardEditorPane.sectionOrder(CardShape.PROJECT).getFirst());
        assertEquals("dates", CardEditorPane.sectionOrder(CardShape.TASK).getFirst());
        assertEquals("text", CardEditorPane.sectionOrder(CardShape.NOTE).getFirst());
        assertEquals(List.of("tasks", "dates", "bibliography", "videos", "repository", "text"),
                CardEditorPane.sectionOrder(CardShape.TOPIC));
        assertEquals(List.of("videos", "tasks", "dates", "bibliography", "repository", "text"),
                CardEditorPane.sectionOrder(CardShape.VIDEO));
    }
}

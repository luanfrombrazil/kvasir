package io.github.luanfrombrazil.secondbrain.graph.view;

import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A task marked done in the collapsed card gives its place to the next one still to do. */
class CollapsedTasksTest {

    private static CardData.Task task(boolean done) {
        return new CardData.Task("t", done);
    }

    @Test
    void theNextTasksToDoTakeThePlaceOfTheDoneOnes() {
        assertEquals(List.of(2, 3), GraphRenderer.collapsedTasks(List.of(task(true), task(true), task(false), task(false))));
        assertEquals(List.of(1, 0), GraphRenderer.collapsedTasks(List.of(task(true), task(false), task(true))));
        assertEquals(List.of(0, 1), GraphRenderer.collapsedTasks(List.of(task(true), task(true), task(true))));
        assertEquals(List.of(0), GraphRenderer.collapsedTasks(List.of(task(false))));
    }
}

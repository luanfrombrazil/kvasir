package io.github.luanfrombrazil.secondbrain.graph.view.shape;

import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The open Módulo: its column scrolls within its content, and the preview closes up on the work now. */
class ExpandedModuleScrollTest {

    @Test
    void theColumnDoesNotScrollPastItsEnds() {
        assertFalse(ExpandedModule.scroll("nothing drawn yet", 50), "a Módulo never drawn has nothing to scroll");
        assertEquals(0, ExpandedModule.offset("nothing drawn yet"));
    }

    @Test
    void aWideInnerGraphShowsTheCurrentCardInTheMiddle() {
        List<Look.Dot> dots = new ArrayList<>();
        List<List<Integer>> columns = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            dots.add(new Look.Dot(Color.RED, i, "c" + i, i == 8));
            columns.add(List.of(i));
        }
        double[] bx = new double[16];
        double[] by = new double[16];
        double[] shift = ExpandedModule.previewLayout(dots, columns, 92, 26, 126, 40, 500, 700, bx, by);
        assertEquals(250, bx[8] + shift[0] + 46, 1e-9, "the card in progress is in the middle of the plate");
        assertEquals(350, by[8] + shift[1] + 13, 1e-9, "one row sits in the middle");

        double[] start = ExpandedModule.previewLayout(dots.stream().map(d -> new Look.Dot(d.color(), d.column(), d.title()))
                .toList(), columns, 92, 26, 126, 40, 500, 700, bx, by);
        assertEquals(16, bx[0] + start[0], 1e-9, "without a current card the start of the graph shows");

        List<Look.Dot> few = dots.subList(0, 3);
        double[] small = ExpandedModule.previewLayout(few, columns.subList(0, 3), 92, 26, 126, 40, 500, 700, bx, by);
        assertTrue(bx[0] + small[0] > 16 && Math.abs((bx[0] + small[0]) - (500 - (bx[2] + small[0] + 92))) < 1e-9,
                "a graph that fits is centered whole");
    }
}

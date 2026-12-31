package io.github.luanfrombrazil.kvasir.graph.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A straight arrow between two open cards leaves from the side, level, and not from the top corner. */
class OpenCardsArrowTest {

    @Test
    void twoOpenCardsSideBySideAreJoinedLevel() {
        // Both from 0 to 300: level at the middle.
        double[] same = GraphRenderer.levelBetween(0, 300, 0, 300);
        assertEquals(150, same[0], 0.01);
        assertEquals(same[0], same[1], 0.01);
        // One lower than the other: level in the heights they share (100 to 300).
        double[] shifted = GraphRenderer.levelBetween(0, 300, 100, 400);
        assertEquals(200, shifted[0], 0.01);
        assertEquals(shifted[0], shifted[1], 0.01);
    }

    @Test
    void withNoHeightSharedEachSideGoesAsFarAsItCan() {
        double[] apart = GraphRenderer.levelBetween(0, 100, 500, 100);
        assertEquals(100 - 24, apart[0], 0.01);
        assertEquals(500 + 24, apart[1], 0.01);
    }
}

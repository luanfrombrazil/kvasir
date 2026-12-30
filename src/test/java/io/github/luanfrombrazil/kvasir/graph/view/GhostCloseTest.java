package io.github.luanfrombrazil.kvasir.graph.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The X at the right of a ghost card dismisses it; the rest of the ghost still creates the card. */
class GhostCloseTest {

    @Test
    void onlyTheRightEndOfAGhostIsItsX() {
        GraphRenderer.Ghost ghost = new GraphRenderer.Ghost("card", "Ementa", null, null, 100, 50, 260, 70);
        assertTrue(ghost.onClose(340, 85));
        assertFalse(ghost.onClose(200, 85));
        assertFalse(ghost.onClose(340, 130));
        GraphRenderer.Ghost file = new GraphRenderer.Ghost("card", "lista.pdf", "element", null, 100, 50, 260, 70);
        assertFalse(file.onClose(340, 85), "a file next to the card has no X");
    }
}

package io.github.luanfrombrazil.kvasir.app;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Flashbang! asks only when a light book is put on screen in a dark window, never for a change in the Aa panel. */
class FlashWarningTest {

    @Test
    void itAsksOnlyWhenABookIsShown() {
        assertTrue(LibraryController.warns(true, true, false), "a light book opened in a dark window");
        assertFalse(LibraryController.warns(false, true, false), "the page made light in the Aa panel");
        assertFalse(LibraryController.warns(true, true, true), "a book the user already chose to see light");
        assertFalse(LibraryController.warns(true, false, false), "no flash: the same brightness, or the transition on");
    }
}

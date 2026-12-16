package io.github.luanfrombrazil.secondbrain.app;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GhostPauseTest {

    @AfterEach
    void reset() {
        GhostPause.load(null);
    }

    @Test
    void threeXInARowOfferToHideTheSuggestions() {
        GhostPause.load(null);
        assertFalse(GhostPause.dismissed(1_000_000));
        assertFalse(GhostPause.dismissed(1_010_000));
        assertTrue(GhostPause.dismissed(1_020_000));
        assertFalse(GhostPause.dismissed(1_030_000), "the offer comes once per streak");
    }

    @Test
    void aLongPauseStartsTheStreakAgain() {
        GhostPause.load(null);
        GhostPause.dismissed(0);
        GhostPause.dismissed(10_000);
        assertFalse(GhostPause.dismissed(10_000 + GhostPause.GAP.toMillis() + 1));
    }

    @Test
    void theyStayHiddenForTheTimeChosenOrUntilTurnedOn() {
        GhostPause.load(null);
        GhostPause.hide(0, Duration.ofDays(1));
        assertTrue(GhostPause.hidden(Duration.ofHours(23).toMillis()));
        assertFalse(GhostPause.hidden(Duration.ofDays(1).toMillis()));
        GhostPause.hide(0, null);
        assertTrue(GhostPause.hidden(Duration.ofDays(3650).toMillis()));
        GhostPause.load(GhostPause.toData());
        assertEquals(GhostPause.FOREVER, GhostPause.toData());
        GhostPause.show();
        assertFalse(GhostPause.hidden(1));
    }
}

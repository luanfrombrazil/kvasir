package io.github.luanfrombrazil.kvasir.shell;

import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortcutsTest {

    @AfterEach
    void backToTheDefaults() {
        Shortcuts.resetAll();
    }

    @Test
    void everyActionStartsWithItsOwnKeysAndNoConflict() {
        assertEquals(Shortcuts.ctrl(KeyCode.S), Shortcuts.of(Shortcuts.COMPILE));
        assertTrue(Shortcuts.conflicts().isEmpty());
        assertFalse(Shortcuts.changedByUser(Shortcuts.COMPILE));
    }

    @Test
    void twoActionsWithTheSameKeysAreAConflict() {
        Shortcuts.set(Shortcuts.REFORMAT, Shortcuts.ctrl(KeyCode.S));
        assertEquals(java.util.Set.of(Shortcuts.COMPILE, Shortcuts.REFORMAT), Shortcuts.conflicts());
        assertEquals(java.util.List.of(Shortcuts.COMPILE), Shortcuts.using(Shortcuts.ctrl(KeyCode.S), Shortcuts.REFORMAT));
        Shortcuts.reset(Shortcuts.REFORMAT);
        assertTrue(Shortcuts.conflicts().isEmpty());
    }

    @Test
    void anActionMayHaveNoKeys() {
        Shortcuts.set(Shortcuts.FIND, null);
        assertNull(Shortcuts.of(Shortcuts.FIND));
        assertEquals("", Shortcuts.text(Shortcuts.FIND));
        assertTrue(Shortcuts.changedByUser(Shortcuts.FIND));
    }

    @Test
    void givingBackTheDefaultKeysIsNotAChange() {
        Shortcuts.set(Shortcuts.UNDO, Shortcuts.ctrl(KeyCode.Z));
        assertFalse(Shortcuts.changedByUser(Shortcuts.UNDO));
    }

    @Test
    void theChoicesSurviveTheSettings() {
        Shortcuts.set(Shortcuts.MODULE + "graph", Shortcuts.ctrlShift(KeyCode.H));
        Shortcuts.set(Shortcuts.FIND, null);
        Map<String, Object> data = Shortcuts.toData();
        Shortcuts.resetAll();
        Shortcuts.load(Map.of("x", 3, Shortcuts.DELETE, "not+a+key+@@"));
        assertEquals(Shortcuts.ctrlShift(KeyCode.G), Shortcuts.of(Shortcuts.MODULE + "graph"));
        Shortcuts.load(data);
        assertEquals(Shortcuts.ctrlShift(KeyCode.H), Shortcuts.of(Shortcuts.MODULE + "graph"));
        assertNull(Shortcuts.of(Shortcuts.FIND));
    }

    @Test
    void listenersHearEveryChange() {
        int[] heard = {0};
        Runnable listener = () -> heard[0]++;
        Shortcuts.addListener(listener);
        Shortcuts.set(Shortcuts.FIND, null);
        Shortcuts.reset(Shortcuts.FIND);
        Shortcuts.removeListener(listener);
        Shortcuts.resetAll();
        assertEquals(2, heard[0]);
    }
}

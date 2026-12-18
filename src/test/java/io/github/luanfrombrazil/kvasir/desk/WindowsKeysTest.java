package io.github.luanfrombrazil.kvasir.desk;

import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WindowsKeysTest {

    /** Only finds the functions of user32: no shortcut is taken and no key is pressed. */
    @Test
    @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void theFunctionsOfWindowsAreFound() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(WindowsKeys::new);
    }

    @AfterEach
    void restore() {
        Shortcuts.reset(Shortcuts.CAPTURE);
    }

    @Test
    void theInboxKeysBecomeTheKeysOfWindows() {
        // MOD_CONTROL 2, MOD_ALT 1 and VK_SPACE 0x20.
        assertArrayEquals(new int[]{3, 0x20}, WindowsKeys.hotKey(Shortcuts.of(Shortcuts.CAPTURE)));
        Shortcuts.set(Shortcuts.CAPTURE, new KeyCodeCombination(KeyCode.J, KeyCombination.CONTROL_DOWN,
                KeyCombination.SHIFT_DOWN));
        // MOD_SHIFT 4 and VK_J 0x4A.
        assertArrayEquals(new int[]{6, 0x4A}, WindowsKeys.hotKey(Shortcuts.of(Shortcuts.CAPTURE)));
        assertArrayEquals(new int[]{1, 0x73}, WindowsKeys.hotKey(new KeyCodeCombination(KeyCode.F4, KeyCombination.ALT_DOWN)));
    }

    @Test
    void keysThatWouldTakeTypingAreNotRegistered() {
        assertNull(WindowsKeys.hotKey(new KeyCodeCombination(KeyCode.A)));
        assertNull(WindowsKeys.hotKey(new KeyCodeCombination(KeyCode.A, KeyCombination.SHIFT_DOWN)));
        assertNull(WindowsKeys.hotKey(KeyCombination.NO_MATCH));
        assertNull(WindowsKeys.hotKey(null));
    }
}

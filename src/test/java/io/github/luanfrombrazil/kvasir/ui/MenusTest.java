package io.github.luanfrombrazil.kvasir.ui;

import javafx.scene.control.MenuItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenusTest {

    @org.junit.jupiter.api.BeforeAll
    static void toolkit() {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
    }

    @Test
    void separatorsNeverStartEndOrRepeat() {
        MenuItem open = Menus.item("Abrir", () -> {
        });
        MenuItem hidden = Menus.item("Oculto", () -> {
        });
        hidden.setVisible(false);
        MenuItem delete = Menus.item("Excluir", () -> {
        });
        List<MenuItem> kept = Menus.tidy(java.util.Arrays.asList(Menus.line(), open, Menus.line(), hidden, null,
                Menus.line(), delete, Menus.line()));
        assertEquals(List.of("Abrir", "", "Excluir"), kept.stream().map(i -> i.getText() == null ? "" : i.getText()).toList());
    }

    @Test
    void theShortcutIsWrittenOnTheRight() {
        MenuItem rename = Menus.item("Renomear", io.github.luanfrombrazil.kvasir.shell.Shortcuts.RENAME, () -> {
        });
        assertEquals("F2", rename.getAccelerator().getName());
    }
}

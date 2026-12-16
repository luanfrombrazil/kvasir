package io.github.luanfrombrazil.secondbrain.ui;

import io.github.luanfrombrazil.secondbrain.shell.Shortcuts;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.ArrayList;
import java.util.List;

/**
 * The right-click menus of the app, all made the same way (docs/interno/menus-de-contexto.md):
 * the shortcut on the right in grey, the item of the double click in bold, a separator between
 * groups and Excluir last. The keys are only written, never registered: whoever handles the key
 * does the action, so a key never runs twice.
 */
public final class Menus {

    private static boolean shortcutsShown = true;

    private Menus() {
    }

    /** Whether the menus show the keys of each item (Configurações › Atalhos). */
    public static boolean shortcutsShown() {
        return shortcutsShown;
    }

    public static void setShortcutsShown(boolean shown) {
        shortcutsShown = shown;
    }

    /** An item; the shortcut is the action's in {@link Shortcuts}, or null for none. */
    public static MenuItem item(String text, String shortcut, Runnable action) {
        MenuItem item = new MenuItem(text);
        if (shortcut != null && shortcutsShown) {
            item.setAccelerator(Shortcuts.of(shortcut));
        }
        item.setOnAction(e -> action.run());
        return item;
    }

    public static MenuItem item(String text, Runnable action) {
        return item(text, null, action);
    }

    /** The item a double click would do, in bold, first in the menu. */
    public static MenuItem main(String text, String shortcut, Runnable action) {
        MenuItem item = item(text, shortcut, action);
        item.getStyleClass().add("menu-main");
        return item;
    }

    /** An item shown grey while it cannot be done. */
    public static MenuItem disabled(MenuItem item, boolean disabled) {
        item.setDisable(disabled);
        return item;
    }

    /** A choice that shows whether it is the current one, such as the state of the card. */
    public static MenuItem choice(String text, boolean chosen, Runnable action) {
        CheckMenuItem item = new CheckMenuItem(text);
        item.setSelected(chosen);
        item.setOnAction(e -> action.run());
        return item;
    }

    /** A choice with a dot of its color, as the states are drawn. */
    public static MenuItem colored(String text, String color, boolean chosen, Runnable action) {
        MenuItem item = choice(text, chosen, action);
        try {
            item.setGraphic(new Circle(5, Color.web(color)));
        } catch (IllegalArgumentException | NullPointerException noColor) {
            // a state without a valid color is listed without its dot
        }
        return item;
    }

    /**
     * The item with a small icon of 16 px before its name, as IntelliJ's New; with no icon, an
     * empty space of the same width, so the names stay in one column.
     */
    public static MenuItem withIcon(MenuItem item, String icon) {
        if (icon == null || icon.isBlank()) {
            javafx.scene.layout.Region blank = new javafx.scene.layout.Region();
            blank.setMinSize(16, 16);
            blank.setPrefSize(16, 16);
            blank.setMaxSize(16, 16);
            item.setGraphic(blank);
        } else {
            item.setGraphic(Icons.icon(icon, 16));
        }
        return item;
    }

    public static Menu sub(String text, List<MenuItem> items) {
        Menu menu = new Menu(text);
        menu.getItems().setAll(tidy(items));
        menu.setDisable(menu.getItems().isEmpty());
        return menu;
    }

    public static SeparatorMenuItem line() {
        return new SeparatorMenuItem();
    }

    /** The menu of these items, without a separator at the ends or two in a row, nor null items. */
    public static ContextMenu menu(List<MenuItem> items) {
        ContextMenu menu = new ContextMenu();
        menu.getItems().setAll(tidy(items));
        return menu;
    }

    static List<MenuItem> tidy(List<MenuItem> items) {
        List<MenuItem> kept = new ArrayList<>();
        for (MenuItem item : items) {
            if (item == null || !item.isVisible()) {
                continue;
            }
            boolean line = item instanceof SeparatorMenuItem;
            if (line && (kept.isEmpty() || kept.getLast() instanceof SeparatorMenuItem)) {
                continue;
            }
            kept.add(item);
        }
        while (!kept.isEmpty() && kept.getLast() instanceof SeparatorMenuItem) {
            kept.removeLast();
        }
        return kept;
    }
}

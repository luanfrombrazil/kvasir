package io.github.luanfrombrazil.secondbrain.graph.view;

import javafx.scene.input.ScrollEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The keys that, held with the wheel, move the graph sideways or up and down instead of zooming,
 * chosen in Configurações › Atalhos. Shift and Ctrl by default.
 */
public final class WheelKeys {

    /** A key held with the wheel, or none for a move left without one. */
    public enum Key {
        SHIFT("Shift"), CTRL("Ctrl"), ALT("Alt"), NONE("Nenhuma");

        private final String text;

        Key(String text) {
            this.text = text;
        }

        @Override
        public String toString() {
            return text;
        }

        boolean held(ScrollEvent e) {
            return switch (this) {
                case SHIFT -> e.isShiftDown();
                case CTRL -> e.isControlDown() || e.isMetaDown();
                case ALT -> e.isAltDown();
                case NONE -> false;
            };
        }
    }

    private static volatile Key horizontal = Key.SHIFT;
    private static volatile Key vertical = Key.CTRL;

    private WheelKeys() {
    }

    public static Key horizontal() {
        return horizontal;
    }

    public static Key vertical() {
        return vertical;
    }

    /** The other move gives up a key taken by this one. */
    public static void setHorizontal(Key key) {
        horizontal = key;
        if (key != Key.NONE && vertical == key) {
            vertical = Key.NONE;
        }
    }

    public static void setVertical(Key key) {
        vertical = key;
        if (key != Key.NONE && horizontal == key) {
            horizontal = Key.NONE;
        }
    }

    /** How far the scroll moves the view, as {x, y}, or null when it zooms. */
    static double[] move(ScrollEvent e) {
        // With Shift some systems send the turn of the wheel as a sideways one.
        double turn = e.getDeltaY() != 0 ? e.getDeltaY() : e.getDeltaX();
        if (horizontal.held(e)) {
            return new double[]{turn, 0};
        }
        if (vertical.held(e)) {
            return new double[]{0, turn};
        }
        return null;
    }

    public static Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("horizontal", horizontal.name());
        data.put("vertical", vertical.name());
        return data;
    }

    /** Reads what was kept; anything else keeps the default. */
    public static void load(Object data) {
        horizontal = Key.SHIFT;
        vertical = Key.CTRL;
        if (data instanceof Map<?, ?> keys) {
            horizontal = read(keys.get("horizontal"), Key.SHIFT);
            vertical = read(keys.get("vertical"), Key.CTRL);
            if (horizontal == vertical && horizontal != Key.NONE) {
                vertical = Key.NONE;
            }
        }
    }

    private static Key read(Object value, Key fallback) {
        try {
            return value == null ? fallback : Key.valueOf(String.valueOf(value));
        } catch (IllegalArgumentException unknown) {
            return fallback;
        }
    }
}

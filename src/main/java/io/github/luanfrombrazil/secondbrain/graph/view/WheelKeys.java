package io.github.luanfrombrazil.secondbrain.graph.view;

import javafx.scene.input.ScrollEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The keys that, held with the wheel, move the graph sideways, up and down, or zoom, chosen in
 * Configurações › Atalhos: Shift, Ctrl and the wheel alone by default. Each key does one thing.
 */
public final class WheelKeys {

    /** A key held with the wheel; Nenhuma is the wheel alone. */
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

    /** What the wheel does. */
    public enum Action {
        HORIZONTAL, VERTICAL, ZOOM
    }

    private static final Map<Action, Key> DEFAULTS = Map.of(Action.HORIZONTAL, Key.SHIFT, Action.VERTICAL, Key.CTRL,
            Action.ZOOM, Key.NONE);
    private static final Map<Action, Key> keys = new java.util.EnumMap<>(DEFAULTS);

    private WheelKeys() {
    }

    public static synchronized Key key(Action action) {
        return keys.get(action);
    }

    public static Key horizontal() {
        return key(Action.HORIZONTAL);
    }

    public static Key vertical() {
        return key(Action.VERTICAL);
    }

    public static Key zoom() {
        return key(Action.ZOOM);
    }

    /** Each key does one thing: the action that had this key takes the one this action had. */
    public static synchronized void set(Action action, Key key) {
        Key before = keys.get(action);
        for (Action other : Action.values()) {
            if (other != action && keys.get(other) == key) {
                keys.put(other, before);
            }
        }
        keys.put(action, key);
    }

    public static void setHorizontal(Key key) {
        set(Action.HORIZONTAL, key);
    }

    public static void setVertical(Key key) {
        set(Action.VERTICAL, key);
    }

    public static void setZoom(Key key) {
        set(Action.ZOOM, key);
    }

    /** What this scroll does: the action of the key held, or of Nenhuma when none is; null for nothing. */
    static synchronized Action action(ScrollEvent e) {
        for (Action action : Action.values()) {
            if (keys.get(action).held(e)) {
                return action;
            }
        }
        boolean plain = !e.isShiftDown() && !e.isControlDown() && !e.isMetaDown() && !e.isAltDown();
        if (plain) {
            for (Action action : Action.values()) {
                if (keys.get(action) == Key.NONE) {
                    return action;
                }
            }
        }
        return null;
    }

    /** Whether no key is held: the wheel alone, which scrolls the column of an opened Módulo. */
    static boolean plain(ScrollEvent e) {
        return !e.isShiftDown() && !e.isControlDown() && !e.isMetaDown() && !e.isAltDown();
    }

    /** How far a move goes, as {x, y}; with Shift some systems send the turn of the wheel as a sideways one. */
    static double[] move(Action action, ScrollEvent e) {
        double turn = e.getDeltaY() != 0 ? e.getDeltaY() : e.getDeltaX();
        return action == Action.HORIZONTAL ? new double[]{turn, 0} : new double[]{0, turn};
    }

    public static synchronized Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("horizontal", keys.get(Action.HORIZONTAL).name());
        data.put("vertical", keys.get(Action.VERTICAL).name());
        data.put("zoom", keys.get(Action.ZOOM).name());
        return data;
    }

    /**
     * Reads what was kept; anything else keeps the default. Two actions on one key, as in a file
     * from before the zoom had its key, leave the second with a free one.
     */
    public static synchronized void load(Object data) {
        keys.clear();
        keys.putAll(DEFAULTS);
        if (!(data instanceof Map<?, ?> saved)) {
            return;
        }
        java.util.Set<Key> taken = java.util.EnumSet.noneOf(Key.class);
        for (Action action : List.of(Action.ZOOM, Action.HORIZONTAL, Action.VERTICAL)) {
            Key key = read(saved.get(action.name().toLowerCase(java.util.Locale.ROOT)), DEFAULTS.get(action));
            if (taken.contains(key)) {
                key = java.util.Arrays.stream(Key.values()).filter(k -> !taken.contains(k)).findFirst().orElseThrow();
            }
            taken.add(key);
            keys.put(action, key);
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

package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.layout.Tunable;
import io.github.luanfrombrazil.kvasir.graph.view.ViewParameters;
import javafx.scene.layout.HBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/** Configurações › Grafo: the numbers the user tunes, saved with the vault. */
final class GraphSettingsWindow {

    private GraphSettingsWindow() {
    }

    static void apply(Map<String, Object> saved, List<Layout> layouts, ViewParameters view) {
        for (Layout layout : layouts) {
            for (Tunable tunable : layout.tunables()) {
                if (saved.get(key(layout, tunable)) instanceof Number value) {
                    tunable.setter().accept(value.doubleValue());
                }
            }
        }
        if (saved.get("arrowWidth") instanceof Number value) {
            view.arrowWidth = value.doubleValue();
        }
    }

    static Map<String, Object> collect(List<Layout> layouts, ViewParameters view) {
        Map<String, Object> values = new HashMap<>();
        for (Layout layout : layouts) {
            for (Tunable tunable : layout.tunables()) {
                values.put(key(layout, tunable), tunable.getter().getAsDouble());
            }
        }
        values.put("arrowWidth", view.arrowWidth);
        return values;
    }

    /** Configurações › Grafo with nothing between the arrows and Avançado. */
    static VBox pane(List<Layout> layouts, ViewParameters view,
                     java.util.function.Consumer<Layout> onLayoutChange, Runnable onViewChange) {
        return pane(layouts, view, onLayoutChange, onViewChange, null);
    }

    /**
     * Configurações › Grafo: the arrows, the mouse wheel, and under Avançado, closed, the physics of
     * each layout. Every value shows from 0 to 100, in steps of 5, whatever the range of the physics
     * behind it, so the user reads a level and not a raw number.
     *
     * @param onLayoutChange receives the layout whose setting changed; onViewChange takes the others
     * @param wheel          what the mouse wheel does on the graph, after the arrows; null for none
     */
    static VBox pane(List<Layout> layouts, ViewParameters view,
                     java.util.function.Consumer<Layout> onLayoutChange, Runnable onViewChange,
                     javafx.scene.Node wheel) {
        VBox box = new VBox(4);
        title(box, "Setas");
        slider(box, "Espessura", 0.5, 8, () -> view.arrowWidth, value -> {
            view.arrowWidth = value;
            onViewChange.run();
        });
        if (wheel != null) {
            title(box, "Roda do mouse");
            box.getChildren().add(wheel);
        }
        VBox advanced = new VBox(4);
        for (Layout layout : layouts) {
            if (!layout.tunables().isEmpty()) {
                title(advanced, layout.name());
                for (Tunable tunable : layout.tunables()) {
                    slider(advanced, tunable.label(), tunable.min(), tunable.max(), tunable.getter(), value -> {
                        tunable.setter().accept(value);
                        onLayoutChange.accept(layout);
                    });
                }
            }
        }
        if (!advanced.getChildren().isEmpty()) {
            javafx.scene.control.TitledPane more = new javafx.scene.control.TitledPane("Avançado", advanced);
            more.setExpanded(false);
            more.setAnimated(false);
            more.getStyleClass().add("settings-advanced");
            VBox.setMargin(more, new javafx.geometry.Insets(14, 0, 0, 0));
            box.getChildren().add(more);
        }
        return box;
    }

    private static String key(Layout layout, Tunable tunable) {
        return layout.name() + " / " + tunable.label();
    }

    private static void title(VBox box, String text) {
        Label label = new Label(text);
        label.getStyleClass().add("group-title");
        box.getChildren().add(label);
    }

    /** The level shown, 0 to 100, of a value between min and max. */
    static int level(double min, double max, double value) {
        double share = max == min ? 0 : (value - min) / (max - min);
        return (int) Math.round(Math.max(0, Math.min(1, share)) * 100);
    }

    /** The value of a level, 0 to 100, between min and max. */
    static double value(double min, double max, int level) {
        return min + (max - min) * Math.max(0, Math.min(100, level)) / 100.0;
    }

    private static void slider(VBox box, String text, double min, double max, DoubleSupplier getter, DoubleConsumer setter) {
        Label name = new Label(text);
        name.getStyleClass().add("label-text");
        Label shown = new Label();
        shown.getStyleClass().add("readout");
        Slider slider = new Slider(0, 100, Math.round(level(min, max, getter.getAsDouble()) / 5.0) * 5);
        slider.setMajorTickUnit(25);
        slider.setMinorTickCount(4);
        slider.setBlockIncrement(5);
        slider.setSnapToTicks(true);
        HBox.setHgrow(slider, javafx.scene.layout.Priority.ALWAYS);
        shown.setMinWidth(32);
        shown.setText(String.valueOf((int) slider.getValue()));
        int[] last = {(int) slider.getValue()};
        slider.valueProperty().addListener((o, a, now) -> {
            int step = (int) (Math.round(now.doubleValue() / 5.0) * 5);
            shown.setText(String.valueOf(step));
            if (step != last[0]) {
                last[0] = step;
                setter.accept(value(min, max, step));
            }
        });
        HBox row = new HBox(10, slider, shown);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        box.getChildren().addAll(name, row);
    }
}

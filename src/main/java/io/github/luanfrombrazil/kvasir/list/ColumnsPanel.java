package io.github.luanfrombrazil.kvasir.list;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Propriedades visíveis: the columns of the list, each shown or hidden by a click and dragged into order. */
final class ColumnsPanel extends VBox {

    private static final Color FAINT = Palette.TEXT_3;

    private final List<CardListView.Column> order = new ArrayList<>();
    private final List<String> shown;
    private final Consumer<List<String>> changed;
    private final VBox rows = new VBox();
    private CardListView.Column dragged;
    private boolean moved;

    ColumnsPanel(List<CardListView.Column> available, List<String> shown, Consumer<List<String>> changed) {
        this.shown = new ArrayList<>(shown);
        this.changed = changed;
        // The ones shown come first, in the order of the list.
        shown.forEach(key -> available.stream().filter(c -> c.key().equals(key)).findFirst().ifPresent(order::add));
        available.stream().filter(c -> !shown.contains(c.key())).forEach(order::add);
        getStyleClass().add("columns-panel");
        Label title = new Label("Propriedades visíveis");
        title.getStyleClass().add("columns-title");
        getChildren().setAll(title, rows);
        draw();
    }

    private void draw() {
        rows.getChildren().setAll(order.stream().map(this::row).toList());
    }

    private Node row(CardListView.Column column) {
        boolean visible = shown.contains(column.key());
        Label name = new Label(column.name());
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox row = new HBox(8, Icons.icon("handle", 14, FAINT), name, space,
                Icons.icon(visible ? "eye" : "close", 14, visible ? Icons.DEFAULT : FAINT));
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("columns-row");
        if (!visible) {
            row.getStyleClass().add("off");
        }
        row.setOnMousePressed(e -> {
            dragged = column;
            moved = false;
        });
        row.setOnMouseDragged(e -> {
            double y = rows.sceneToLocal(e.getSceneX(), e.getSceneY()).getY();
            int to = Math.clamp((long) (y / row.getHeight()), 0, order.size() - 1);
            int from = order.indexOf(dragged);
            if (to != from) {
                order.remove(from);
                order.add(to, dragged);
                // The row under the mouse keeps the gesture: only its place among the others changes.
                Node node = rows.getChildren().get(from);
                List<Node> nodes = new ArrayList<>(rows.getChildren());
                nodes.remove(from);
                nodes.add(to, node);
                rows.getChildren().setAll(nodes);
                moved = true;
            }
        });
        row.setOnMouseReleased(e -> {
            if (!moved) {
                if (!shown.remove(column.key())) {
                    shown.add(column.key());
                }
            }
            draw();
            changed.accept(order.stream().map(CardListView.Column::key).filter(shown::contains).toList());
        });
        return row;
    }
}

package io.github.luanfrombrazil.kvasir.note;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;

/** Compor documento: the title, the notes in order and the options, over a corner of the graph. */
public final class ComposePanel extends VBox {

    public record Item(String id, String title) {
    }

    /** Receives what the user does. */
    public interface Host {

        /** The notes were dragged into another order, or one was taken out. */
        void reordered(List<String> ids);

        void generate();

        void close();
    }

    private static final double ROW = 40;
    private static final int MAX_ROWS = 8;

    private final Host host;
    private final List<Item> items = new ArrayList<>();
    private final TextField title = new TextField();
    private final Label path = new Label();
    private final VBox rows = new VBox(8);
    private final CheckBox unified = new CheckBox();
    private final HBox classes = new HBox(2);
    private final javafx.scene.control.ToggleGroup classGroup = new javafx.scene.control.ToggleGroup();
    private final Button generate = new Button("Gerar PDF");
    private final Label status = new Label();
    private final ScrollPane scroll = new ScrollPane(rows);
    private Item dragged;

    public ComposePanel(Host host) {
        this.host = host;
        getStyleClass().add("compose-panel");
        Label name = new Label("Compor documento");
        name.getStyleClass().add("compose-title");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        Button close = new Button();
        close.setGraphic(Icons.icon("close", 14));
        close.getStyleClass().add("icon-button");
        close.setAccessibleText("Fechar");
        close.setOnAction(e -> host.close());
        HBox head = new HBox(8, Icons.icon("document", 16), name, space, close);
        head.setAlignment(Pos.CENTER_LEFT);
        Label titleName = new Label("Título");
        titleName.getStyleClass().add("compose-label");
        path.getStyleClass().add("compose-label");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        generate.getStyleClass().add("primary-button");
        generate.setOnAction(e -> host.generate());
        generate.setMinWidth(USE_PREF_SIZE);
        status.getStyleClass().add("compose-status");
        status.setWrapText(true);
        HBox.setHgrow(status, Priority.ALWAYS);
        status.setMaxWidth(Double.MAX_VALUE);
        HBox end = new HBox(8, status, generate);
        end.setAlignment(Pos.CENTER_RIGHT);
        classes.getStyleClass().add("reader-segmented");
        classes.setMaxWidth(USE_PREF_SIZE);
        for (String kind : ComposedDocument.CLASSES) {
            javafx.scene.control.ToggleButton button = new javafx.scene.control.ToggleButton(kind);
            button.setUserData(kind);
            button.setToggleGroup(classGroup);
            classes.getChildren().add(button);
        }
        // A click on the one that is on keeps it on.
        classGroup.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null && was != null) {
                classGroup.selectToggle(was);
            }
        });
        setDocumentClass("article");
        classes.disableProperty().bind(unified.selectedProperty().not());
        getChildren().setAll(head, titleName, title, classes, path, scroll,
                option(unified, "Unificar LaTeX", true), end);
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
        show(List.of());
    }

    private static Node option(CheckBox box, String text, boolean on) {
        box.getStyleClass().add("switch");
        box.setSelected(on);
        box.setAccessibleText(text);
        Label name = new Label(text);
        name.getStyleClass().add("compose-option");
        name.setLabelFor(box);
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox row = new HBox(8, name, space, box);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    public void show(List<Item> notes) {
        items.clear();
        items.addAll(notes);
        path.setText("Caminho · " + items.size() + (items.size() == 1 ? " nota" : " notas"));
        generate.setDisable(items.isEmpty());
        draw();
        int shown = Math.min(items.size(), MAX_ROWS);
        double height = shown == 0 ? 0 : shown * ROW - 8;
        scroll.setMinHeight(height);
        scroll.setPrefHeight(height);
        scroll.setMaxHeight(height);
    }

    private void draw() {
        rows.getChildren().setAll(items.stream().map(this::row).toList());
    }

    private Node row(Item item) {
        Label number = new Label(String.valueOf(items.indexOf(item) + 1));
        number.getStyleClass().add("compose-number");
        Label name = new Label(item.title());
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        Button remove = new Button();
        remove.setGraphic(Icons.icon("close", 12));
        remove.getStyleClass().add("icon-button");
        remove.setAccessibleText("Tirar " + item.title());
        remove.setOnAction(e -> host.reordered(items.stream().filter(i -> i != item).map(Item::id).toList()));
        HBox row = new HBox(8, Icons.icon("handle", 12, Palette.TEXT_3), number, name, remove);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("compose-row");
        row.setOnMousePressed(e -> dragged = item);
        row.setOnMouseDragged(e -> {
            double y = rows.sceneToLocal(e.getSceneX(), e.getSceneY()).getY();
            int to = Math.clamp((long) (y / ROW), 0, items.size() - 1);
            int from = items.indexOf(dragged);
            if (from >= 0 && to != from) {
                items.remove(from);
                items.add(to, dragged);
                // The row under the mouse keeps the gesture: only its place among the others changes.
                List<Node> nodes = new ArrayList<>(rows.getChildren());
                nodes.add(to, nodes.remove(from));
                rows.getChildren().setAll(nodes);
            }
        });
        row.setOnMouseReleased(e -> {
            if (dragged != null) {
                dragged = null;
                host.reordered(items.stream().map(Item::id).toList());
            }
        });
        return row;
    }

    public String title() {
        return title.getText().strip();
    }

    public void setTitle(String text) {
        title.setText(text);
    }

    /** article, report or book. */
    public void setDocumentClass(String name) {
        classGroup.getToggles().stream().filter(t -> name.equals(t.getUserData())).findFirst()
                .ifPresent(classGroup::selectToggle);
    }

    public String documentClass() {
        return classGroup.getSelectedToggle() == null ? "article" : (String) classGroup.getSelectedToggle().getUserData();
    }

    public boolean unified() {
        return unified.isSelected();
    }

    /** For tests. */
    void setUnified(boolean on) {
        unified.setSelected(on);
    }

    public ComposedDocument.Options options() {
        return unified() ? new ComposedDocument.Options(documentClass(), true) : new ComposedDocument.Options(null, false);
    }

    /** What the compiler is doing, or the problem it found. */
    public void setStatus(String text, boolean busy) {
        status.setText(text);
        generate.setDisable(busy || items.isEmpty());
    }
}

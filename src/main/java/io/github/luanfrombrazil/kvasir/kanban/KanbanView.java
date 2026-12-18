package io.github.luanfrombrazil.kvasir.kanban;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.List;
import java.util.Objects;

/**
 * The board: one column per option of the grouped property, side by side, scrolling sideways.
 * Dragging a card to another column changes its value; where it lands inside the column comes
 * from the sorting, never from where it was dropped.
 */
public final class KanbanView extends ScrollPane {

    public static final double COLUMN_WIDTH = 264;
    /** Marks a drag that carries a card, so drops from outside the board are ignored. */
    private static final String DRAG_PREFIX = "kvasir-card:";

    private final HBox columnsBox = new HBox(12);
    private KanbanEditor editor;
    private List<KanbanColumn> columns = List.of();
    private String selected;
    private final java.util.Map<String, Node> cardNodes = new java.util.HashMap<>();

    public KanbanView() {
        columnsBox.setPadding(new Insets(24));
        columnsBox.setSpacing(16);
        columnsBox.setFillHeight(false);
        columnsBox.setAlignment(Pos.TOP_LEFT);
        setContent(columnsBox);
        setHbarPolicy(ScrollBarPolicy.AS_NEEDED);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);
        getStyleClass().add("kanban");
        setFocusTraversable(true);
        // Enter on the selected card opens it with its note, as the double click does.
        addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER && selected != null && editor != null
                    && !(e.getTarget() instanceof javafx.scene.control.TextInputControl)) {
                editor.editCard(selected);
                e.consume();
            }
        });
    }

    private void create(KanbanColumn column) {
        if (editor != null) {
            editor.createCardIn(column.id());
        }
    }

    public void setEditor(KanbanEditor editor) {
        this.editor = editor;
    }

    public void show(List<KanbanColumn> newColumns) {
        columns = List.copyOf(newColumns);
        cardNodes.clear();
        columnsBox.getChildren().setAll(columns.stream().map(this::column).toList());
    }

    public List<KanbanColumn> columns() {
        return columns;
    }

    public String selectedCard() {
        return selected;
    }

    private Node column(KanbanColumn column) {
        Circle dot = new Circle(5, column.color());
        Label name = new Label(column.name());
        name.getStyleClass().add("kanban-column-name");
        Label count = new Label(String.valueOf(column.cards().size()));
        count.getStyleClass().add("label-text");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        Button add = new Button();
        add.setGraphic(Icons.icon("plus", 16));
        add.getStyleClass().add("icon-button");
        add.setTooltip(new javafx.scene.control.Tooltip("Novo card em " + column.name()));
        add.setOnAction(e -> create(column));
        HBox header = new HBox(8, dot, name, count, space, add);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(0, 0, 6, 4));

        VBox cards = new VBox(8);
        column.cards().forEach(card -> cards.getChildren().add(card(card)));
        Button newCard = new Button("Novo card", Icons.icon("plus", 14));
        newCard.getStyleClass().add("kanban-new-card");
        newCard.setMaxWidth(Double.MAX_VALUE);
        newCard.setOnAction(e -> create(column));

        // As in the screens, a column is only as tall as its cards; the board scrolls as a whole.
        VBox box = new VBox(8, header, cards, newCard);
        box.setPadding(new Insets(10, 8, 8, 8));
        box.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        box.setPrefWidth(COLUMN_WIDTH);
        box.setMinWidth(COLUMN_WIDTH);
        box.getStyleClass().add("kanban-column");
        acceptDrops(box, column);
        return box;
    }

    private void acceptDrops(VBox box, KanbanColumn column) {
        box.setOnDragOver(e -> {
            String id = draggedCard(e.getDragboard());
            if (id != null && !inColumn(column, id)) {
                e.acceptTransferModes(TransferMode.MOVE);
            }
            e.consume();
        });
        box.setOnDragEntered(e -> {
            String id = draggedCard(e.getDragboard());
            if (id != null && !inColumn(column, id)) {
                box.getStyleClass().add("drop-target");
            }
        });
        box.setOnDragExited(e -> box.getStyleClass().remove("drop-target"));
        box.setOnDragDropped(e -> {
            String id = draggedCard(e.getDragboard());
            boolean done = id != null && editor != null;
            if (done) {
                selected = id;
                editor.moveCard(id, column.id());
            }
            e.setDropCompleted(done);
            e.consume();
        });
    }

    private static boolean inColumn(KanbanColumn column, String cardId) {
        return column.cards().stream().anyMatch(card -> card.id().equals(cardId));
    }

    private static String draggedCard(Dragboard board) {
        return board.hasString() && board.getString().startsWith(DRAG_PREFIX)
                ? board.getString().substring(DRAG_PREFIX.length()) : null;
    }

    private Node card(KanbanCard card) {
        // The state as a tab on the top left, as a folder's (Figma, Visualizações).
        Region stripe = new Region();
        stripe.getStyleClass().add("kanban-tab");
        stripe.setMinHeight(6);
        stripe.setPrefHeight(6);
        stripe.setMaxWidth(66);
        stripe.setStyle("-fx-background-color: " + web(card.stateColor()) + ";");

        Label title = new Label(card.title());
        title.getStyleClass().add("kanban-card-title");
        title.setWrapText(true);
        VBox body = new VBox(8, title);
        // The type with its icon and the next date as a chip, on one line, as in the screens.
        HBox meta = new HBox(10);
        meta.setAlignment(Pos.CENTER_LEFT);
        if (!card.typeName().isEmpty()) {
            Label type = new Label(card.typeName(), Icons.icon("course", 13));
            type.getStyleClass().add("card-meta");
            type.setGraphicTextGap(6);
            meta.getChildren().add(type);
        }
        if (!card.dateLabel().isEmpty()) {
            Label date = new Label(card.dateLabel(), Icons.icon("calendar", 12));
            date.getStyleClass().addAll("card-meta", "date-chip");
            date.setGraphicTextGap(5);
            meta.getChildren().add(date);
        }
        if (!meta.getChildren().isEmpty()) {
            body.getChildren().add(meta);
        }
        if (card.showsProgress() || card.tasksTotal() > 0) {
            body.getChildren().add(progress(card));
        }
        body.setPadding(new Insets(9, 12, 10, 12));

        body.getStyleClass().add("kanban-card");
        if (card.inError()) {
            body.getStyleClass().add("in-error");
        }
        if (card.id().equals(selected)) {
            body.getStyleClass().add("selected");
        }
        Node face = body;
        if (card.module()) {
            // A Módulo is a pile of its cards, as in the graph.
            Region back1 = new Region();
            back1.getStyleClass().add("kanban-card-behind");
            Region back2 = new Region();
            back2.getStyleClass().add("kanban-card-behind");
            StackPane pile = new StackPane(back2, back1, body);
            StackPane.setMargin(back2, new Insets(6, 0, 0, 6));
            StackPane.setMargin(back1, new Insets(3, 3, 3, 3));
            StackPane.setMargin(body, new Insets(0, 6, 6, 0));
            face = pile;
        }
        VBox node = new VBox(stripe, face);
        VBox.setMargin(stripe, new Insets(0, 0, 0, 8));
        node.getStyleClass().add("kanban-item");
        cardNodes.put(card.id(), body);
        node.setOnContextMenuRequested(e -> {
            if (editor != null) {
                select(card.id());
                editor.cardSelected(card.id());
                editor.cardMenu(card.id(), e.getScreenX(), e.getScreenY());
                e.consume();
            }
        });
        node.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY || editor == null) {
                return;
            }
            select(card.id());
            requestFocus();
            if (e.getClickCount() == 2) {
                editor.editCard(card.id());
            } else {
                editor.cardSelected(card.id());
            }
        });
        node.setOnDragDetected(e -> {
            Dragboard board = node.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.putString(DRAG_PREFIX + card.id());
            board.setContent(content);
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            board.setDragView(node.snapshot(parameters, null), e.getX(), e.getY());
            e.consume();
        });
        return node;
    }

    /** The bar and, when the card has tasks, the count next to it. */
    private Node progress(KanbanCard card) {
        Region track = new Region();
        track.getStyleClass().add("kanban-progress-track");
        Region fill = new Region();
        fill.getStyleClass().add("kanban-progress-fill");
        StackPane bar = new StackPane(track, fill);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMinHeight(4);
        bar.setMaxHeight(4);
        fill.maxWidthProperty().bind(bar.widthProperty().multiply(Math.clamp(card.progress(), 0, 1)));
        HBox.setHgrow(bar, Priority.ALWAYS);
        HBox row = new HBox(8, bar);
        row.setAlignment(Pos.CENTER_LEFT);
        if (card.tasksTotal() > 0) {
            Label count = new Label(card.tasksDone() + "/" + card.tasksTotal());
            count.getStyleClass().add("progress-count");
            row.getChildren().add(count);
        }
        if (!card.showsProgress()) {
            bar.setVisible(false);
        }
        return row;
    }

    /**
     * The title of a card on the board edited in place, all selected: Enter keeps the new name,
     * Esc the old one.
     */
    public void startRename(String cardId, java.util.function.Consumer<String> renamed) {
        startRename(cardId, null, null, renamed, () -> {
        });
    }

    /**
     * The field over the title of a card, with this text and hint (null keeps the title and no hint);
     * ended runs once the field closes, typed into or not.
     */
    public void startRename(String cardId, String text, String prompt, java.util.function.Consumer<String> renamed,
                            Runnable ended) {
        Node node = cardNodes.get(cardId);
        if (!(node instanceof VBox body) || body.getChildren().isEmpty()
                || !(body.getChildren().getFirst() instanceof Label title)) {
            ended.run();
            return;
        }
        javafx.scene.control.TextField field = io.github.luanfrombrazil.kvasir.ui.InlineName.rename(
                text == null ? title.getText() : text,
                renamed, () -> {
                    int at = body.getChildren().indexOf(renaming);
                    if (at >= 0) {
                        body.getChildren().set(at, title);
                    }
                    renaming = null;
                    ended.run();
                });
        if (prompt != null) {
            field.setPromptText(prompt);
        }
        renaming = field;
        body.getChildren().set(0, field);
    }

    private javafx.scene.control.TextField renaming;

    private void select(String id) {

        if (!Objects.equals(id, selected)) {
            if (selected != null && cardNodes.containsKey(selected)) {
                cardNodes.get(selected).getStyleClass().remove("selected");
            }
            selected = id;
            cardNodes.get(id).getStyleClass().add("selected");
        }
    }

    private static String web(Color color) {
        return String.format("#%02x%02x%02x", Math.round(color.getRed() * 255),
                Math.round(color.getGreen() * 255), Math.round(color.getBlue() * 255));
    }
}

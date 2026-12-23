package io.github.luanfrombrazil.kvasir.list;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * The Lista module (5.6): one line per card, with the chosen properties as columns. A click on a
 * heading sorts by it, and again inverts; the headings can be dragged to change the order.
 */
public final class CardListView extends StackPane {

    /** The column that is always there, first: the card's title. */
    public static final String TITLE = "title";
    private static final String EMPTY = "—";
    private static final double HEAD_HEIGHT = 40;
    private static final double ROW_HEIGHT = 41;
    private static final double BAR_WIDTH = 100;
    private static final Color ACCENT = Palette.ACCENT;
    /** Titles and texts sort as they are read in Portuguese: Álgebra with the A, Cálculo before Circuitos. */
    private static final java.text.Collator WORDS = java.text.Collator.getInstance(java.util.Locale.of("pt", "BR"));

    /** A column the user may show: its key, as the rows' cells name it, and its heading. */
    public record Column(String key, String name) {
    }

    private final TableView<ListRow> table = new TableView<>();
    private ListEditor editor;
    private List<Column> available = List.of();
    /** While the list is being filled, its own changes are not the user's. */
    private boolean filling;

    public CardListView() {
        getStyleClass().add("card-list");
        table.getStyleClass().add("card-list-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(ROW_HEIGHT);
        table.setMinHeight(HEAD_HEIGHT + ROW_HEIGHT);
        // As tall as its lines, so Novo card comes right under the last one; it scrolls when they do not fit.
        table.prefHeightProperty().bind(javafx.beans.binding.Bindings.size(table.getItems())
                .map(size -> HEAD_HEIGHT + ROW_HEIGHT * Math.max(1, size.intValue()) + 3));
        table.setPlaceholder(new Label("Nenhum card"));
        table.setRowFactory(view -> {
            TableRow<ListRow> row = new TableRow<>();
            row.setOnContextMenuRequested(e -> {
                if (row.getItem() != null && editor != null) {
                    table.getSelectionModel().select(row.getItem());
                    editor.cardMenu(row.getItem().id(), e.getScreenX(), e.getScreenY());
                    e.consume();
                }
            });
            row.setOnMouseClicked(e -> {
                if (row.getItem() != null && e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2
                        && editor != null) {
                    editor.editCard(row.getItem().id());
                }
            });
            return row;
        });
        table.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (!filling && now != null && editor != null) {
                editor.cardSelected(now.id());
            }
        });
        table.setOnKeyPressed(e -> {
            ListRow selected = table.getSelectionModel().getSelectedItem();
            if (e.getCode() == KeyCode.ENTER && selected != null && editor != null) {
                editor.editCard(selected.id());
                e.consume();
            }
        });
        // Told after the table is done with the click or the drag: the answer fills the table again.
        table.setOnSort(e -> {
            if (!filling) {
                Platform.runLater(this::sortChanged);
            }
        });
        table.getColumns().addListener((ListChangeListener<TableColumn<ListRow, ?>>) change -> {
            if (!filling) {
                Platform.runLater(() -> {
                    if (editor != null) {
                        editor.columnsChanged(shownColumns());
                    }
                });
            }
        });
        Button create = new Button("Novo card", Icons.icon("plus", 14));
        create.getStyleClass().add("list-new");
        create.setMaxWidth(Double.MAX_VALUE);
        create.setMinHeight(Region.USE_PREF_SIZE);
        create.setOnAction(e -> {
            if (editor != null) {
                editor.createCard();
            }
        });
        VBox frame = new VBox(table, create);
        frame.getStyleClass().add("card-list-frame");
        frame.setMaxHeight(Region.USE_PREF_SIZE);
        setAlignment(frame, Pos.TOP_CENTER);
        getChildren().add(frame);
    }

    public void setEditor(ListEditor editor) {
        this.editor = editor;
    }

    /**
     * Shows the rows with the columns asked for, in that order, sorted by one of them.
     *
     * @param available every column the user may show, in the order the chooser lists them
     * @param shown     the keys of the columns shown, besides the title, in order
     * @param sortBy    the key of the column it sorts by, or null to keep the rows' order
     */
    public void show(List<Column> available, List<String> shown, List<ListRow> rows, String sortBy, boolean descending) {
        filling = true;
        try {
            String selected = selectedCard();
            this.available = List.copyOf(available);
            List<TableColumn<ListRow, ?>> columns = new ArrayList<>();
            columns.add(titleColumn());
            for (String key : shown) {
                available.stream().filter(c -> c.key().equals(key)).findFirst()
                        .ifPresent(column -> columns.add(column(column)));
            }
            table.getColumns().setAll(columns);
            table.getItems().setAll(rows);
            table.getSortOrder().clear();
            columns.stream().filter(c -> Objects.equals(c.getId(), sortBy)).findFirst().ifPresent(column -> {
                column.setSortType(descending ? TableColumn.SortType.DESCENDING : TableColumn.SortType.ASCENDING);
                table.getSortOrder().add(column);
            });
            table.sort();
            markSorted();
            if (selected != null) {
                rows.stream().filter(r -> r.id().equals(selected)).findFirst()
                        .ifPresent(r -> table.getSelectionModel().select(r));
            }
        } finally {
            filling = false;
        }
    }

    /** The card of the selected line, or null. */
    public String selectedCard() {
        ListRow row = table.getSelectionModel().getSelectedItem();
        return row == null ? null : row.id();
    }

    /** For tests and the module: the rows in the order shown. */
    public List<ListRow> shownRows() {
        return List.copyOf(table.getItems());
    }

    /** The keys of the columns shown after the title, in order. */
    public List<String> shownColumns() {
        return table.getColumns().stream().map(TableColumn::getId).filter(id -> !TITLE.equals(id)).toList();
    }

    /** Colunas: which ones are shown and in what order; the headings can be dragged too. */
    public void chooseColumns(Node under) {
        ColumnsPanel panel = new ColumnsPanel(available, shownColumns(), columns -> {
            if (editor != null) {
                editor.columnsChanged(columns);
            }
        });
        panel.getStylesheets().setAll(under.getScene().getStylesheets());
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setAnchorLocation(PopupWindow.AnchorLocation.CONTENT_TOP_RIGHT);
        popup.getContent().setAll(panel);
        Bounds box = under.localToScreen(under.getBoundsInLocal());
        popup.show(under, box.getMaxX(), box.getMaxY() + 6);
    }

    /** Selects a line, as a click would. */
    public void select(String cardId) {
        table.getItems().stream().filter(r -> r.id().equals(cardId)).findFirst().ifPresent(row -> {
            table.getSelectionModel().select(row);
            table.scrollTo(row);
        });
    }

    @Override
    public void requestFocus() {
        table.requestFocus();
    }

    /** The heading it sorts by carries the sign of the order, right after its name. */
    private void markSorted() {
        for (TableColumn<ListRow, ?> column : table.getColumns()) {
            boolean sorted = table.getSortOrder().contains(column);
            column.setGraphic(sorted ? Icons.icon("sort", 14, ACCENT) : null);
        }
    }

    private void sortChanged() {
        markSorted();
        if (editor == null) {
            return;
        }
        if (table.getSortOrder().isEmpty()) {
            editor.sortChanged(null, false);
            return;
        }
        TableColumn<ListRow, ?> column = table.getSortOrder().getFirst();
        editor.sortChanged(column.getId(), column.getSortType() == TableColumn.SortType.DESCENDING);
    }

    private TableColumn<ListRow, ListRow> titleColumn() {
        TableColumn<ListRow, ListRow> column = new TableColumn<>("Título");
        column.setId(TITLE);
        column.setSortNode(new Pane());
        column.setReorderable(false);
        column.setMinWidth(180);
        column.setPrefWidth(240);
        column.setCellValueFactory(data -> new javafx.beans.property.SimpleObjectProperty<>(data.getValue()));
        column.setComparator(Comparator.comparing(ListRow::title, WORDS));
        column.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(ListRow row, boolean empty) {
                super.updateItem(row, empty);
                if (empty || row == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label title = new Label(row.title());
                title.getStyleClass().add("list-title");
                setText(null);
                setGraphic(title);
            }
        });
        return column;
    }

    private TableColumn<ListRow, ListRow.Cell> column(Column spec) {
        TableColumn<ListRow, ListRow.Cell> column = new TableColumn<>(spec.name());
        column.setId(spec.key());
        column.setSortNode(new Pane());
        // Wide enough for a state such as "Em andamento" and a date such as "Entrega · 29/12" whole.
        column.setMinWidth(spec.key().equals("state") || spec.key().startsWith("selection:") ? 140
                : spec.key().equals("next-date") ? 160 : 90);
        column.setPrefWidth(150);
        column.setCellValueFactory(data -> new javafx.beans.property.SimpleObjectProperty<>(
                data.getValue().cells().get(spec.key())));
        // Empty cells go last going up; going down the table turns the whole order around.
        column.setComparator(CardListView::compareCells);
        column.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(ListRow.Cell cell, boolean empty) {
                super.updateItem(cell, empty);
                getStyleClass().remove("list-empty");
                if (empty) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                if (cell == null || cell.text() == null || cell.text().isBlank()) {
                    setText(EMPTY);
                    setGraphic(null);
                    getStyleClass().add("list-empty");
                    return;
                }
                if (cell.color() != null) {
                    Label pill = new Label(cell.text(), new Circle(4, cell.color()));
                    pill.getStyleClass().add("list-pill");
                    setText(null);
                    setGraphic(pill);
                } else {
                    setText(cell.text());
                    setGraphic(cell.progress() != null ? bar(cell.progress())
                            : cell.icon() != null ? Icons.icon(cell.icon(), 14) : null);
                }
            }
        });
        return column;
    }

    private static Node bar(double progress) {
        Rectangle track = new Rectangle(BAR_WIDTH, 4);
        track.getStyleClass().add("list-bar");
        Rectangle done = new Rectangle(BAR_WIDTH * Math.clamp(progress, 0, 1), 4);
        done.getStyleClass().add("list-bar-done");
        for (Rectangle part : List.of(track, done)) {
            part.setArcWidth(4);
            part.setArcHeight(4);
        }
        return new Group(track, done);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compareCells(ListRow.Cell a, ListRow.Cell b) {
        Comparable left = a == null ? null : a.order();
        Comparable right = b == null ? null : b.order();
        if (left == null || right == null) {
            return left == right ? 0 : left == null ? 1 : -1;
        }
        if (left instanceof String a1 && right instanceof String b1) {
            return WORDS.compare(a1, b1);
        }
        if (!left.getClass().equals(right.getClass())) {
            return left.toString().compareTo(right.toString());
        }
        return left.compareTo(right);
    }
}

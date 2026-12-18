package io.github.luanfrombrazil.kvasir.search;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The Busca module (D-84): a side panel that finds cards and passages of notes in every
 * track. It knows nothing of cards: a source answers each query with results.
 */
public final class SearchPanel extends VBox {

    /**
     * @param id     handed back when the result is opened
     * @param detail the track, or the passage of the note that matched
     * @param color  the color of the card's state
     */
    public record Result(String id, String title, String detail, Color color) {
    }

    private final TextField field = new TextField();
    private final ListView<Result> results = new ListView<>();
    private final Label empty = new Label();

    public SearchPanel(Function<String, List<Result>> source, Consumer<String> open) {
        super(8);
        getStyleClass().addAll("explorer", "search-panel");
        Label title = new Label("Busca");
        title.getStyleClass().add("panel-title");
        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setMinHeight(28);

        field.setPromptText("Buscar");
        field.getStyleClass().add("search-field");
        Node icon = Icons.icon("search", 14);
        StackPane search = new StackPane(field, icon);
        StackPane.setAlignment(icon, Pos.CENTER_LEFT);
        StackPane.setMargin(icon, new Insets(0, 0, 0, 10));

        results.getStyleClass().add("search-results");
        results.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Result item, boolean isEmpty) {
                super.updateItem(item, isEmpty);
                setText(null);
                if (isEmpty || item == null) {
                    setGraphic(null);
                    return;
                }
                Rectangle mark = new Rectangle(10, 10, Color.TRANSPARENT);
                mark.setStroke(item.color());
                mark.setArcWidth(3);
                mark.setArcHeight(3);
                Label name = new Label(item.title());
                name.setMinWidth(0);
                Label detail = new Label(item.detail());
                detail.getStyleClass().add("home-meta");
                detail.setMinWidth(0);
                VBox texts = new VBox(2, name, detail);
                texts.setMinWidth(0);
                HBox row = new HBox(8, mark, texts);
                row.setAlignment(Pos.TOP_LEFT);
                row.setPadding(new Insets(2, 0, 2, 0));
                row.setMinWidth(0);
                row.prefWidthProperty().bind(results.widthProperty().subtract(24));
                setGraphic(row);
            }
        });
        results.setOnMouseClicked(e -> {
            Result item = results.getSelectionModel().getSelectedItem();
            if (item != null) {
                open.accept(item.id());
            }
        });
        results.setOnKeyPressed(e -> {
            Result item = results.getSelectionModel().getSelectedItem();
            if (e.getCode() == KeyCode.ENTER && item != null) {
                open.accept(item.id());
            }
        });
        empty.getStyleClass().add("home-empty");
        results.setPlaceholder(empty);
        VBox.setVgrow(results, Priority.ALWAYS);

        field.textProperty().addListener((o, before, now) -> {
            String query = now == null ? "" : now.strip();
            results.getItems().setAll(query.isEmpty() ? List.of() : source.apply(query));
            empty.setText(query.isEmpty() ? "" : "Nada encontrado.");
        });
        // ↓ goes from the field to the results, ↵ opens the first one.
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && !results.getItems().isEmpty()) {
                results.requestFocus();
                results.getSelectionModel().selectFirst();
            } else if (e.getCode() == KeyCode.ENTER && !results.getItems().isEmpty()) {
                open.accept(results.getItems().getFirst().id());
            }
        });
        getChildren().setAll(header, search, results);
        setPadding(new Insets(8, 12, 12, 12));
    }

    public void focusField() {
        field.requestFocus();
        field.selectAll();
    }
}

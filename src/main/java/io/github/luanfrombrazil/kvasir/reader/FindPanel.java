package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.Pages.Mark;
import io.github.luanfrombrazil.kvasir.reader.Pages.Place;
import io.github.luanfrombrazil.kvasir.text.Fold;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The search in the document: the passages found, each with its chapter and its page. */
final class FindPanel extends VBox {

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");
    private static final double TALLEST = 440;

    private final Pages pages;
    private final Consumer<Mark> open;
    private final TextField field = new TextField();
    private final Label count = ReaderDrawer.meta("");
    private final VBox rows = new VBox(4);
    private final ScrollPane scroll = ReaderDrawer.scroll(rows);

    FindPanel(Pages pages, Consumer<Mark> open) {
        super(10);
        this.pages = pages;
        this.open = open;
        getStyleClass().add("reader-find");
        field.setPromptText("Palavra ou trecho");
        field.getStyleClass().add("reader-find-text");
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox box = new HBox(8, Icons.icon("search", 16), field);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("reader-find-field");
        field.focusedProperty().addListener((o, was, now) -> box.pseudoClassStateChanged(ON, now));
        field.setOnAction(e -> search());
        // As tall as what was found, up to a limit.
        rows.heightProperty().addListener((o, was, now) -> scroll.setPrefViewportHeight(Math.min(TALLEST, now.doubleValue())));
        scroll.setMinHeight(0);
        getChildren().setAll(box);
        setPrefWidth(360);
        setMaxSize(360, Region.USE_PREF_SIZE);
    }

    void focusField() {
        field.requestFocus();
        field.selectAll();
    }

    /** Buscar no livro: the words go in the field and are searched at once. */
    void searchFor(String words) {
        field.setText(words);
        search();
    }

    private void search() {
        String words = field.getText();
        count.setText("Buscando…");
        rows.getChildren().clear();
        getChildren().setAll(getChildren().getFirst(), count);
        pages.find(words, found -> {
            if (words.equals(field.getText())) {
                fill(found, words);
            }
        });
    }

    private void fill(List<Place> found, String words) {
        count.setText(found.isEmpty() ? "Nada encontrado." : found.size() == 1 ? "1 resultado" : found.size() + " resultados");
        rows.getChildren().clear();
        if (found.isEmpty()) {
            return;
        }
        getChildren().setAll(getChildren().getFirst(), count, scroll);
        List<Label> numbers = new ArrayList<>();
        for (Place place : found) {
            Label chapter = new Label(pages.chapterOf(place.at()));
            chapter.getStyleClass().add("reader-meta");
            chapter.setMinWidth(0);
            chapter.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(chapter, Priority.ALWAYS);
            Label number = ReaderDrawer.number(place.at());
            numbers.add(number);
            VBox row = new VBox(4, new HBox(8, chapter, number), passage(place.title(), words));
            row.getStyleClass().addAll("reader-place", "reader-found");
            row.setOnMouseClicked(e -> {
                rows.getChildren().forEach(r -> r.pseudoClassStateChanged(ON, r == row));
                open.accept(place.at());
            });
            rows.getChildren().add(row);
        }
        ReaderDrawer.fillNumbers(pages, numbers);
    }

    /** The passage with the words looked for in bold. */
    private static Node passage(String text, String words) {
        String wanted = Fold.plain(words);
        int at = Fold.plain(text).indexOf(wanted);
        int from = at < 0 ? 0 : Math.min(text.length(), at);
        int to = at < 0 ? 0 : Math.min(text.length(), at + wanted.length());
        TextFlow flow = new TextFlow(words(text.substring(0, from), "reader-found-text"),
                words(text.substring(from, to), "reader-found-words"), words(text.substring(to), "reader-found-text"));
        flow.setMinWidth(0);
        return flow;
    }

    private static Text words(String text, String style) {
        Text node = new Text(text);
        node.getStyleClass().add(style);
        return node;
    }
}

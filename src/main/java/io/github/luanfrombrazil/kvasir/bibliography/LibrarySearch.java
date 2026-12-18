package io.github.luanfrombrazil.kvasir.bibliography;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.io.IOException;
import java.util.List;

/**
 * Buscar livro: the works of the Biblioteca and, under them, the ones found online by title, author,
 * ISBN or DOI. Opened for a card, a pick joins its bibliography.
 */
public final class LibrarySearch extends VBox {

    /** Online only after a pause in the typing, and not for a couple of letters. */
    private static final double TYPING_PAUSE_MILLIS = 600;
    private static final int MIN_ONLINE = 4;

    /**
     * @param cards  in how many cards the work is
     * @param inCard already in the card the search was opened for
     * @param cover  the picture of its cover, or null
     */
    public record Row(Reference work, int cards, boolean inCard, String cover) {
    }

    /** Receives what the user does. */
    public interface Host {

        List<Row> works();

        /** Called away from the JavaFX thread. */
        List<Reference> online(String query) throws IOException;

        void pick(Reference work);

        /** Adicionar: a work found online joins the Biblioteca. */
        void add(Reference work);

        void remove(Reference work);

        void close();
    }

    private final Host host;
    private final TextField field = new TextField();
    private final VBox rows = new VBox();
    private final VBox online = new VBox();
    private final PauseTransition typing = new PauseTransition(Duration.millis(TYPING_PAUSE_MILLIS));
    private final Label count = new Label();
    private final String place;
    private int request;

    /** @param place what the search was opened for: a card or a track */
    public LibrarySearch(String place, String text, Host host) {
        this.host = host;
        this.place = place;
        getStyleClass().add("library-search");
        Label title = new Label("Biblioteca");
        title.getStyleClass().add("library-search-title");
        count.getStyleClass().add("library-search-detail");
        VBox names = new VBox(1, title, count);
        HBox.setHgrow(names, Priority.ALWAYS);
        Button close = new Button();
        close.setGraphic(Icons.icon("close", 16));
        close.getStyleClass().add("icon-button");
        close.setAccessibleText("Fechar");
        close.setOnAction(e -> host.close());
        HBox head = new HBox(10, Icons.icon("book", 20), names, close);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("library-search-head");
        field.setPromptText("Título, autor, ISBN ou DOI");
        field.setText(text);
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox box = new HBox(8, Icons.icon("search", 16), field);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("library-search-field");
        ScrollPane scroll = new ScrollPane(new VBox(rows, online));
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().setAll(head, box, scroll);
        field.textProperty().addListener((o, was, now) -> search());
        field.setOnAction(e -> {
            typing.stop();
            searchOnline();
        });
        typing.setOnFinished(e -> searchOnline());
        search();
    }

    public void focusField() {
        field.requestFocus();
        field.end();
    }

    /** Draws the works again, after one was added or taken out. */
    public void refresh() {
        List<Row> all = host.works();
        count.setText(place + " · " + all.size() + (all.size() == 1 ? " livro" : " livros"));
        String query = field.getText().strip();
        List<Row> found = all.stream().filter(row -> query.isEmpty() || row.work().matches(query)).limit(40).toList();
        rows.getChildren().clear();
        if (!found.isEmpty()) {
            rows.getChildren().add(heading("Na biblioteca"));
            found.forEach(row -> rows.getChildren().add(inLibrary(row)));
        }
    }

    private void search() {
        refresh();
        request++;
        online.getChildren().clear();
        typing.stop();
        if (field.getText().strip().length() >= MIN_ONLINE) {
            typing.playFromStart();
        }
    }

    private void searchOnline() {
        String query = field.getText().strip();
        if (query.isEmpty()) {
            return;
        }
        int mine = ++request;
        online.getChildren().setAll(heading("Online"), note("Buscando…"));
        Thread.ofVirtual().start(() -> {
            List<Reference> found;
            try {
                found = host.online(query);
            } catch (IOException | RuntimeException e) {
                found = null;
            }
            List<Reference> works = found;
            Platform.runLater(() -> {
                if (mine == request) {
                    showOnline(works);
                }
            });
        });
    }

    private void showOnline(List<Reference> found) {
        online.getChildren().setAll(heading("Online"));
        if (found == null) {
            online.getChildren().add(note("Sem resposta da busca online"));
            return;
        }
        List<Row> mine = host.works();
        List<Reference> others = found.stream()
                .filter(work -> mine.stream().noneMatch(row -> row.work().sameAs(work))).toList();
        if (others.isEmpty()) {
            online.getChildren().add(note("Nada encontrado"));
        }
        for (Reference work : others) {
            Button add = new Button("Adicionar");
            add.getStyleClass().add("library-search-add");
            add.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            HBox row = row(work, null, add);
            add.setOnAction(e -> {
                host.add(work);
                online.getChildren().remove(row);
                if (online.getChildren().size() == 1) {
                    online.getChildren().clear();
                }
                refresh();
            });
            online.getChildren().add(row);
        }
    }

    private Node inLibrary(Row row) {
        Label uses = new Label("usado em " + row.cards() + (row.cards() == 1 ? " card" : " cards"));
        uses.getStyleClass().add("library-search-uses");
        uses.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        uses.setVisible(row.cards() > 0);
        HBox line = row(row.work(), row.cover(), uses);
        if (row.inCard()) {
            line.getChildren().add(Icons.icon("check", 14));
        }
        if (!row.work().file()) {
            Button remove = new Button();
            remove.setGraphic(Icons.icon("close", 12));
            remove.getStyleClass().addAll("icon-button", "library-search-remove");
            remove.setTooltip(new Tooltip("Tirar da Biblioteca"));
            remove.setAccessibleText("Tirar da Biblioteca");
            remove.setOnAction(e -> {
                host.remove(row.work());
                refresh();
            });
            line.getChildren().add(remove);
        }
        line.getStyleClass().add("library-search-mine");
        line.setOnMouseClicked(e -> host.pick(row.work()));
        return line;
    }

    private static HBox row(Reference work, String cover, Node end) {
        StackPane picture = new StackPane();
        picture.getStyleClass().add("library-search-cover");
        if (cover != null) {
            ImageView image = new ImageView(new Image(cover, 56, 80, false, true, true));
            image.setFitWidth(28);
            image.setFitHeight(40);
            picture.getChildren().add(image);
        }
        VBox text = new VBox(1, line(work.title(), "library-search-name"));
        if (!work.about().isEmpty()) {
            text.getChildren().add(line(work.about(), "library-search-about"));
        }
        String code = work.isbn() != null ? "ISBN " + work.isbn() : work.doi() != null ? "DOI " + work.doi() : "";
        String detail = work.file() ? code.isEmpty() ? "Arquivo na Biblioteca" : code + " · Arquivo na Biblioteca" : code;
        if (!detail.isEmpty()) {
            text.getChildren().add(line(detail, "library-search-detail"));
        }
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(12, picture, text, end);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("library-search-row");
        return row;
    }

    private static Label line(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        label.setMinWidth(0);
        return label;
    }

    private static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("library-search-heading");
        return label;
    }

    private static Label note(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("library-search-note");
        return label;
    }
}

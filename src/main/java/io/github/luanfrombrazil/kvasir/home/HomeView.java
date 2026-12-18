package io.github.luanfrombrazil.kvasir.home;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;

import java.util.List;

/**
 * The start page (Início B, D-84): the shortcuts at the top and, below, what was changed
 * lately, what is coming and what is being read, from every track. It shows only what it is
 * given; it never reads cards or books itself.
 */
public final class HomeView extends ScrollPane {

    private static final double COLUMN = 300;

    /**
     * A card changed lately.
     *
     * @param state the color of the card's state, for the bar on its left
     * @param track the color of the track, for the dot before its name
     * @param when  "há 40 min", "ontem"...
     */
    public record Recent(String id, String title, String trackName, Color state, Color track, String when) {
    }

    /**
     * A date of a card, today, soon, or late.
     *
     * @param detail "Prova · Eng. de Computação"
     * @param when   "Hoje 14:00", "Amanhã", "Ter 19"
     * @param today  shown in the blue chip
     */
    public record Upcoming(String id, String title, String detail, Color state, Color track, String when,
                           boolean today) {
    }

    /**
     * A book being read.
     *
     * @param coverImage the real cover, or null for the color
     * @param progress from 0 to 1
     * @param where    "p. 182" or "62%"
     */
    public record Reading(String id, String title, String author, Color cover, String coverImage, double progress,
                          String where) {
    }

    /** What the start page asks the app to do. */
    public interface Actions {
        void newNote();

        void newTrack();

        void goToFile();

        void commands();

        /** The note of the day in the Diário. */
        void today();

        void openCard(String id);

        void openBook(String id);
    }

    private final Actions actions;
    private final HBox columns = new HBox(24);

    public HomeView(Actions actions) {
        this.actions = actions;
        getStyleClass().add("home");
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        HBox shortcuts = new HBox(8,
                shortcut("document", "Nova nota", "Ctrl N", actions::newNote),
                shortcut("calendar", "Hoje", null, actions::today),
                shortcut("vault", "Nova trilha", "Ctrl Shift N", actions::newTrack),
                shortcut("search", "Ir para arquivo", "Ctrl Space", actions::goToFile),
                shortcut("command", "Comandos", "Ctrl P", actions::commands));
        shortcuts.setAlignment(Pos.CENTER);
        columns.setAlignment(Pos.TOP_CENTER);
        VBox page = new VBox(44, shortcuts, columns);
        page.setAlignment(Pos.TOP_CENTER);
        page.setPadding(new Insets(122, 24, 48, 24));
        page.getStyleClass().add("home-page");
        setContent(page);
        show(List.of(), List.of(), List.of());
    }

    public void show(List<Recent> recent, List<Upcoming> upcoming, List<Reading> reading) {
        columns.getChildren().setAll(
                column("clock", "Recentes", recent.stream().map(this::recentItem).toList(), "Nada recente."),
                column("calendar", "Próximos", upcoming.stream().map(this::upcomingItem).toList(),
                        "Nada nos próximos dias."),
                column("book", "Continuar lendo", reading.stream().map(this::readingItem).toList(),
                        "Nenhum livro aberto."));
    }

    private Node shortcut(String icon, String name, String keys, Runnable action) {
        Label text = new Label(name);
        HBox content = new HBox(8, Icons.icon(icon, 16), text);
        content.setMinHeight(20);
        if (keys != null) {
            Label key = new Label(keys);
            key.getStyleClass().add("key-hint");
            content.getChildren().add(key);
        }
        content.setAlignment(Pos.CENTER_LEFT);
        Button button = new Button();
        button.setGraphic(content);
        button.getStyleClass().add("home-shortcut");
        button.setAccessibleText(name);
        button.setOnAction(e -> action.run());
        return button;
    }

    private Node column(String icon, String title, List<Node> items, String empty) {
        Label heading = new Label(title, Icons.icon(icon, 16));
        heading.setGraphicTextGap(8);
        heading.getStyleClass().add("home-heading");
        VBox column = new VBox(8, heading);
        VBox.setMargin(heading, new Insets(0, 0, 4, 0));
        if (items.isEmpty()) {
            Label none = new Label(empty);
            none.getStyleClass().add("home-empty");
            column.getChildren().add(none);
        } else {
            column.getChildren().addAll(items);
        }
        column.setMinWidth(COLUMN);
        column.setPrefWidth(COLUMN);
        column.setMaxWidth(COLUMN);
        return column;
    }

    private Node recentItem(Recent item) {
        Label when = new Label(item.when());
        when.getStyleClass().add("home-meta");
        return item(item.state(), item.title(), item.track(), item.trackName(), when, () -> actions.openCard(item.id()));
    }

    private Node upcomingItem(Upcoming item) {
        Label when = new Label(item.when());
        when.getStyleClass().add(item.today() ? "today-chip" : "home-meta");
        return item(item.state(), item.title(), item.track(), item.detail(), when, () -> actions.openCard(item.id()));
    }

    /** A card of the lists: the state bar, the title, the track's dot and name, and the time on the right. */
    private Node item(Color state, String title, Color track, String detail, Label when, Runnable open) {
        Region bar = new Region();
        bar.getStyleClass().add("home-state");
        bar.setStyle("-fx-background-color: " + web(state) + ";");
        Label name = new Label(title);
        name.getStyleClass().add("home-title");
        name.setMinWidth(0);
        Label sub = new Label(detail, new Circle(3, track));
        sub.setGraphicTextGap(6);
        sub.getStyleClass().add("home-meta");
        sub.setMinWidth(0);
        VBox texts = new VBox(3, name, sub);
        texts.setMinWidth(0);
        HBox.setHgrow(texts, Priority.ALWAYS);
        when.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(9, bar, texts, when);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("home-item");
        row.setOnMouseClicked(e -> open.run());
        return row;
    }

    private Node readingItem(Reading item) {
        Node cover = coverOf(item);
        Label title = new Label(item.title());
        title.getStyleClass().add("home-title");
        title.setMinWidth(0);
        Label author = new Label(item.author());
        author.getStyleClass().add("home-meta");
        author.setMinWidth(0);
        Region track = new Region();
        track.getStyleClass().add("progress-track");
        Region fill = new Region();
        fill.getStyleClass().add("progress-fill");
        fill.maxWidthProperty().bind(track.widthProperty().multiply(Math.max(0, Math.min(1, item.progress()))));
        StackPane progress = new StackPane(track, fill);
        StackPane.setAlignment(fill, Pos.CENTER_LEFT);
        progress.setMinHeight(3);
        progress.setPrefHeight(3);
        progress.setMaxHeight(3);
        HBox.setHgrow(progress, Priority.ALWAYS);
        Label where = new Label(item.where());
        where.getStyleClass().add("home-mono");
        HBox progressRow = new HBox(20, progress, where);
        progressRow.setAlignment(Pos.CENTER_LEFT);
        VBox texts = new VBox(3, title, author, new Pane(), progressRow);
        texts.setMinWidth(0);
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox row = new HBox(12, cover, texts);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("home-item", "home-book");
        row.setOnMouseClicked(e -> actions.openBook(item.id()));
        return row;
    }

    /** The real cover, cut to fit, or the color of the drawn one. */
    private static Node coverOf(Reading item) {
        Rectangle clip = new Rectangle(36, 50);
        clip.setArcWidth(4);
        clip.setArcHeight(4);
        if (item.coverImage() == null) {
            clip.setFill(item.cover());
            return clip;
        }
        javafx.scene.image.ImageView view = new javafx.scene.image.ImageView(
                new javafx.scene.image.Image(item.coverImage(), 72, 100, false, true, false));
        view.setFitWidth(36);
        view.setFitHeight(50);
        view.setClip(clip);
        return view;
    }

    private static String web(Color color) {
        return String.format("#%02x%02x%02x", (int) Math.round(color.getRed() * 255),
                (int) Math.round(color.getGreen() * 255), (int) Math.round(color.getBlue() * 255));
    }
}

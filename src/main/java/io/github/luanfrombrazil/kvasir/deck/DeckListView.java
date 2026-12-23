package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * The Flashcards module (5.11, D-115): the decks of the vault as a list (L1) or as covers (L2),
 * filtered as the Estante is. Each deck is studied as in Anki. The view knows only the rows it is
 * given; what a click does is the host's.
 */
public final class DeckListView extends VBox {

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final int SHOWN_CARDS = 3;

    /**
     * One deck as the list shows it.
     *
     * @param color     the color of the spine, as #rrggbb
     * @param track     the name of its track
     * @param cards     the titles of the linked cards, in order
     */
    public record Row(String id, String name, String color, String track, int fresh, int learning, int review,
                      List<String> cards) {

        public int due() {
            return fresh + learning + review;
        }
    }

    /** What the clicks ask of the app. */
    public interface Actions {

        /** Estudar on a row, or on a cover. */
        default void study(String deckId) {
        }

        /** Estudar tudo: every deck shown with something due. */
        default void studyAll(List<String> deckIds) {
        }

        /** A double click: the page of the deck. */
        default void open(String deckId) {
        }

        /** Novo baralho, with the name typed in its row. */
        default void create(String name) {
        }

        /** Renomear, with the name typed in its row. */
        default void rename(String deckId, String name) {
        }

        /** The right click: on the chosen decks, or on the empty space when there are none. */
        default void menu(List<String> deckIds, double screenX, double screenY) {
        }
    }

    /** Todos, Com pendentes, Em dia. */
    public enum Filter {
        ALL("Todos"), DUE("Com pendentes"), UP_TO_DATE("Em dia");

        private final String label;

        Filter(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        boolean accepts(Row row) {
            return switch (this) {
                case ALL -> true;
                case DUE -> row.due() > 0;
                case UP_TO_DATE -> row.due() == 0;
            };
        }
    }

    private final Label count = new Label();
    private final TextField search = new TextField();
    private final Button studyAll = new Button();
    private final HBox filters = new HBox(8);
    private final VBox content = new VBox();
    private List<Row> rows = List.of();
    private Actions actions = new Actions() {
    };
    private Filter filter = Filter.ALL;
    private String track;
    private boolean covers;
    private final java.util.LinkedHashSet<String> chosen = new java.util.LinkedHashSet<>();
    private String renaming;
    private boolean naming;

    public DeckListView() {
        getStyleClass().addAll("shelf", "deck-list");
        Label title = new Label("Flashcards");
        title.getStyleClass().add("shelf-title");
        count.getStyleClass().add("home-meta");
        search.setPromptText("Baralho, card…");
        search.getStyleClass().add("shelf-search");
        search.textProperty().addListener((o, a, b) -> fill());
        Node searchIcon = Icons.icon("search", 16);
        StackPane searchBox = new StackPane(search, searchIcon);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 10));
        searchBox.setPrefWidth(240);
        searchBox.setMaxWidth(240);
        Button create = new Button("Novo baralho", Icons.icon("plus", 14));
        create.getStyleClass().add("deck-new");
        create.setOnAction(e -> startNaming());
        studyAll.getStyleClass().add("primary-button");
        studyAll.setOnAction(e -> actions.studyAll(shown().stream().filter(r -> r.due() > 0).map(Row::id).toList()));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(12, title, count, space, searchBox, create, studyAll);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setMargin(count, new Insets(6, 0, 0, 0));
        filters.setAlignment(Pos.CENTER_LEFT);
        VBox top = new VBox(20, header, filters);
        top.setPadding(new Insets(24, 32, 20, 32));

        content.getStyleClass().add("deck-content");
        content.setPadding(new Insets(0, 32, 32, 32));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("shelf-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        scroll.setOnContextMenuRequested(e -> {
            chosen.clear();
            fill();
            actions.menu(List.of(), e.getScreenX(), e.getScreenY());
            e.consume();
        });
        scroll.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && !chosen.isEmpty()) {
                chosen.clear();
                fill();
            }
        });
        getChildren().addAll(top, scroll);
        fill();
    }

    public void setActions(Actions actions) {
        this.actions = actions == null ? new Actions() {
        } : actions;
    }

    /** The decks to show, already counted for today. */
    public void show(List<Row> rows) {
        this.rows = List.copyOf(rows);
        if (track != null && rows.stream().noneMatch(r -> track.equals(r.track()))) {
            track = null;
        }
        fill();
    }

    public void setFilter(Filter filter) {
        this.filter = filter;
        fill();
    }

    public void setTrack(String track) {
        this.track = track;
        fill();
    }

    /** Lista (false) or Capas (true). */
    public void setCovers(boolean covers) {
        this.covers = covers;
        fill();
    }

    public boolean covers() {
        return covers;
    }

    /** The rows that pass the filter, the track and the search, in order. */
    public List<Row> shown() {
        String query = search.getText() == null ? "" : search.getText().strip().toLowerCase(Locale.ROOT);
        return rows.stream()
                .filter(filter::accepts)
                .filter(r -> track == null || track.equals(r.track()))
                .filter(r -> query.isEmpty() || r.name().toLowerCase(Locale.ROOT).contains(query)
                        || r.cards().stream().anyMatch(c -> c.toLowerCase(Locale.ROOT).contains(query)))
                .toList();
    }

    /** The decks picked, by click, Ctrl+click or Selecionar tudo, in the order of the list. */
    public List<String> chosen() {
        List<String> ids = shown().stream().map(Row::id).filter(chosen::contains).toList();
        return ids;
    }

    /** Selecionar tudo: every deck shown. */
    public void selectAll() {
        chosen.clear();
        shown().forEach(r -> chosen.add(r.id()));
        fill();
    }

    public void choose(List<String> deckIds) {
        chosen.clear();
        chosen.addAll(deckIds);
        fill();
    }

    /** Renomear (F2): the name of the deck becomes a field; Enter keeps, Esc gives up. */
    public void startRenaming(String deckId) {
        renaming = deckId;
        fill();
    }

    /** Novo baralho: a row with the name to type; Enter creates, Esc gives up. */
    public void startNaming() {
        naming = true;
        fill();
    }

    private void fill() {
        count.setText(rows.size() == 1 ? "1 baralho" : rows.size() + " baralhos");
        int due = shown().stream().mapToInt(Row::due).sum();
        studyAll.setText("Estudar tudo  " + due);
        studyAll.setDisable(due == 0);
        fillFilters();
        List<Row> shown = shown();
        content.getChildren().clear();
        if (covers) {
            FlowPane grid = new FlowPane(16, 16);
            grid.getStyleClass().add("deck-covers");
            if (naming) {
                grid.getChildren().add(nameField());
            }
            shown.forEach(row -> grid.getChildren().add(cover(row)));
            content.getChildren().add(grid);
            return;
        }
        content.getChildren().add(headerRow());
        if (naming) {
            HBox line = new HBox(nameField());
            line.getStyleClass().add("deck-row");
            line.setPadding(new Insets(8, 12, 8, 16));
            content.getChildren().add(line);
        }
        shown.forEach(row -> content.getChildren().add(row(row)));
    }

    private void fillFilters() {
        filters.getChildren().clear();
        for (Filter option : Filter.values()) {
            Button chip = new Button(option.label());
            chip.getStyleClass().add("shelf-chip");
            chip.pseudoClassStateChanged(ON, option == filter);
            chip.setOnAction(e -> setFilter(option));
            filters.getChildren().add(chip);
        }
        Region divider = new Region();
        divider.getStyleClass().add("bar-divider");
        HBox.setMargin(divider, new Insets(0, 4, 0, 4));
        Button tracks = new Button(track == null ? "Todas as trilhas" : track, Icons.icon("chevron-down", 14));
        tracks.setContentDisplay(ContentDisplay.RIGHT);
        tracks.setGraphicTextGap(6);
        tracks.getStyleClass().add("shelf-chip");
        tracks.setOnAction(e -> {
            ContextMenu menu = new ContextMenu();
            ToggleGroup group = new ToggleGroup();
            List<String> names = new ArrayList<>(rows.stream().map(Row::track).filter(Objects::nonNull)
                    .distinct().sorted().toList());
            names.addFirst(null);
            for (String name : names) {
                RadioMenuItem item = new RadioMenuItem(name == null ? "Todas as trilhas" : name);
                item.setToggleGroup(group);
                item.setSelected(Objects.equals(name, track));
                item.setOnAction(a -> setTrack(name));
                menu.getItems().add(item);
            }
            menu.show(tracks, javafx.geometry.Side.BOTTOM, 0, 4);
        });
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox switcher = new HBox(0, toggle("list", "Lista", !covers, () -> setCovers(false)),
                toggle("grid", "Capas", covers, () -> setCovers(true)));
        switcher.getStyleClass().add("shelf-switch");
        filters.getChildren().addAll(divider, tracks, space, switcher);
    }

    private Button toggle(String icon, String tip, boolean on, Runnable action) {
        Button button = new Button();
        button.setGraphic(Icons.icon(icon, 16, on ? Palette.TEXT : Icons.DEFAULT));
        button.getStyleClass().add("shelf-toggle");
        button.pseudoClassStateChanged(ON, on);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> action.run());
        return button;
    }

    private Node headerRow() {
        HBox line = columns(label("Baralho"), label("Novos"), label("Aprendendo"), label("Revisar"), label("Ligado a"),
                new Pane());
        line.getStyleClass().add("deck-head");
        return line;
    }

    private static Label label(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("deck-head-label");
        return label;
    }

    /** The columns of a line: the name grows, the counts are narrow, Ligado a takes the rest. */
    private static HBox columns(Node name, Node fresh, Node learning, Node review, Node cards, Node end) {
        Region[] fixed = {(Region) fresh, (Region) learning, (Region) review};
        for (Region region : fixed) {
            region.setMinWidth(96);
            region.setPrefWidth(96);
        }
        if (name instanceof Region r) {
            r.setMinWidth(240);
            r.setPrefWidth(280);
        }
        if (cards instanceof Region r) {
            r.setMinWidth(120);
            HBox.setHgrow(r, Priority.ALWAYS);
            r.setMaxWidth(Double.MAX_VALUE);
        }
        if (end instanceof Region r) {
            r.setMinWidth(96);
            r.setPrefWidth(96);
        }
        HBox line = new HBox(8, name, fresh, learning, review, cards, end);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setPadding(new Insets(8, 12, 8, 16));
        return line;
    }

    private Node row(Row row) {
        Region spine = new Region();
        spine.getStyleClass().add("deck-spine");
        spine.setStyle("-fx-background-color: " + color(row) + ";");
        spine.setMinWidth(4);
        spine.setPrefWidth(4);
        Label name = new Label(row.name(), Icons.icon("layers", 16));
        name.setGraphicTextGap(10);
        name.getStyleClass().add("deck-name");
        HBox title = new HBox(row.id().equals(renaming) ? renameField(row) : name);
        title.setAlignment(Pos.CENTER_LEFT);

        HBox chips = new HBox(6);
        chips.setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < Math.min(SHOWN_CARDS, row.cards().size()); i++) {
            Label chip = new Label(row.cards().get(i));
            chip.getStyleClass().add("deck-card-chip");
            chips.getChildren().add(chip);
        }
        if (row.cards().size() > SHOWN_CARDS) {
            Label more = new Label("+" + (row.cards().size() - SHOWN_CARDS));
            more.getStyleClass().add("deck-card-chip");
            chips.getChildren().add(more);
        }

        StackPane end = new StackPane();
        end.setAlignment(Pos.CENTER_RIGHT);
        Button study = new Button("Estudar");
        study.getStyleClass().addAll("primary-button", "deck-study");
        study.setOnAction(e -> actions.study(row.id()));
        Label upToDate = new Label("em dia");
        upToDate.getStyleClass().add("deck-up-to-date");
        HBox line = columns(title, count(row.fresh(), "deck-new-count"), count(row.learning(), "deck-learning-count"),
                count(row.review(), "deck-review-count"), chips, end);
        HBox box = new HBox(spine, line);
        HBox.setHgrow(line, Priority.ALWAYS);
        box.getStyleClass().add("deck-row");
        boolean isSelected = chosen.contains(row.id());
        box.pseudoClassStateChanged(SELECTED, isSelected);
        Runnable showEnd = () -> {
            boolean active = box.isHover() || chosen.contains(row.id());
            end.getChildren().setAll(row.due() == 0 ? List.of(upToDate) : active ? List.of(study) : List.of());
        };
        box.hoverProperty().addListener((o, a, b) -> showEnd.run());
        showEnd.run();
        box.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (e.getClickCount() == 2) {
                actions.open(row.id());
            } else {
                click(row.id(), e.isShortcutDown());
            }
            e.consume();
        });
        menu(box, row.id());
        box.setUserData(row.id());
        return box;
    }

    private void click(String id, boolean toggle) {
        if (toggle) {
            if (!chosen.remove(id)) {
                chosen.add(id);
            }
        } else {
            chosen.clear();
            chosen.add(id);
        }
        fill();
    }

    private void menu(Node box, String id) {
        box.setOnContextMenuRequested(e -> {
            if (!chosen.contains(id)) {
                chosen.clear();
                chosen.add(id);
                fill();
            }
            actions.menu(chosen(), e.getScreenX(), e.getScreenY());
            e.consume();
        });
    }

    private static Node count(int n, String style) {
        Label label = new Label(String.valueOf(n));
        label.getStyleClass().addAll("deck-count", n == 0 ? "deck-zero-count" : style);
        return label;
    }

    private Node cover(Row row) {
        Region spine = new Region();
        spine.getStyleClass().add("deck-spine");
        spine.setStyle("-fx-background-color: " + color(row) + ";");
        spine.setPrefWidth(6);
        Label name = new Label(row.name());
        name.getStyleClass().add("deck-cover-name");
        name.setWrapText(true);
        HBox counts = new HBox(10, count(row.fresh(), "deck-new-count"), count(row.learning(), "deck-learning-count"),
                count(row.review(), "deck-review-count"));
        Pane space = new Pane();
        VBox.setVgrow(space, Priority.ALWAYS);
        Node bottom;
        if (row.due() == 0) {
            Label upToDate = new Label("em dia");
            upToDate.getStyleClass().add("deck-up-to-date");
            bottom = upToDate;
        } else {
            Button study = new Button("Estudar");
            study.getStyleClass().addAll("primary-button", "deck-study");
            study.setOnAction(e -> actions.study(row.id()));
            bottom = study;
        }
        VBox body = new VBox(10, Icons.icon("layers", 18), row.id().equals(renaming) ? renameField(row) : name, space,
                counts, bottom);
        body.setPadding(new Insets(14));
        HBox box = new HBox(spine, body);
        HBox.setHgrow(body, Priority.ALWAYS);
        box.getStyleClass().add("deck-cover");
        box.setPrefSize(180, 220);
        box.setMinSize(180, 220);
        box.setMaxSize(180, 220);
        box.pseudoClassStateChanged(SELECTED, chosen.contains(row.id()));
        box.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (e.getClickCount() == 2) {
                actions.open(row.id());
            } else {
                click(row.id(), e.isShortcutDown());
            }
            e.consume();
        });
        menu(box, row.id());
        box.setUserData(row.id());
        return box;
    }

    private Node renameField(Row row) {
        TextField field = io.github.luanfrombrazil.kvasir.ui.InlineName.rename(row.name(),
                name -> actions.rename(row.id(), name), () -> {
                    renaming = null;
                    javafx.application.Platform.runLater(this::fill);
                });
        field.setPrefWidth(240);
        javafx.application.Platform.runLater(() -> {
            field.requestFocus();
            field.selectAll();
        });
        return field;
    }

    private Node nameField() {
        TextField field = new TextField();
        field.setPromptText("Nome do baralho");
        field.getStyleClass().add("deck-name-field");
        field.setPrefWidth(280);
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                String name = field.getText() == null ? "" : field.getText().strip();
                naming = false;
                if (!name.isEmpty()) {
                    actions.create(name);
                }
                fill();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                naming = false;
                fill();
                e.consume();
            }
        });
        field.focusedProperty().addListener((o, was, now) -> {
            if (!now && naming) {
                naming = false;
                String name = field.getText() == null ? "" : field.getText().strip();
                if (!name.isEmpty()) {
                    actions.create(name);
                }
                javafx.application.Platform.runLater(this::fill);
            }
        });
        javafx.application.Platform.runLater(field::requestFocus);
        return field;
    }

    private static String color(Row row) {
        return row.color() == null ? Palette.hex(Palette.ACCENT) : row.color();
    }
}

package io.github.luanfrombrazil.kvasir.app;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Configurações in a window of its own (modelagem 5.10): the categories on the left, in three
 * groups (the app, one trilha, the modules), and the chosen one on the right. Each page is built
 * again when it is chosen, so it always shows what is saved now.
 */
final class SettingsWindow {

    static final String GENERAL = "Geral";
    static final String STATES = "Estados, seleções e nota";
    static final String EDITOR = "Editor";
    /** The note's format and preamble are on the page of the states (30/12/2026). */
    static final String NOTE = STATES;
    static final String ACTIONS = "Ações e atalhos";
    static final String DEFAULT_VIEW = "Visualização";
    static final String GRAPH = "Grafo";
    static final String CALENDAR = "Calendário";
    static final String FLASHCARDS = "Flashcards";
    static final String FOCUS = "Foco";
    static final String GIT = "Git";
    static final String NOTICES = "Notificações";
    static final String LIBRARY = "Biblioteca";
    static final String APPEARANCE = "Aparência";
    static final String AI = "IA (MCP)";

    /** A titled group of the categories; the trilha's group has the trilha to choose under its title. */
    record Group(String title, List<String> categories) {
    }

    static final Group APP = new Group("Kvasir", List.of(GENERAL, EDITOR, ACTIONS, APPEARANCE, NOTICES, GIT, AI));
    static final Group TRACK = new Group("Trilha", List.of(STATES, DEFAULT_VIEW));
    static final Group MODULE = new Group("Módulos", List.of(LIBRARY, GRAPH, CALENDAR, FLASHCARDS, FOCUS));
    static final List<Group> GROUPS = List.of(APP, TRACK, MODULE);

    /** The categories, in the order of the groups. */
    static final List<String> CATEGORIES = GROUPS.stream().flatMap(g -> g.categories().stream()).toList();

    /** The height of one category in the list. */
    private static final double CELL = 34;

    private final Stage stage = new Stage();
    private final VBox groups = new VBox();
    private final List<ListView<String>> lists = new java.util.ArrayList<>();
    private final ScrollPane content = new ScrollPane();
    private final Map<String, Supplier<Node>> pages;
    private final Predicate<String> shown;
    private final Supplier<Node> trackChoice;
    private String selected;

    /**
     * @param pages       what each category shows, by its name; a category without a page is left out
     * @param shown       whether a category is in the list now (the page of a module hidden is not)
     * @param trackChoice the trilha the group Trilha is about, to choose under its title; null for none
     */
    SettingsWindow(Window owner, List<String> stylesheets, Map<String, Supplier<Node>> pages,
                   Predicate<String> shown, Supplier<Node> trackChoice) {
        this.pages = new LinkedHashMap<>(pages);
        this.shown = shown;
        this.trackChoice = trackChoice;
        groups.getStyleClass().add("settings-groups");
        ScrollPane sideScroll = new ScrollPane(groups);
        sideScroll.setFitToWidth(true);
        sideScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sideScroll.getStyleClass().add("settings-side-scroll");
        sideScroll.setPrefWidth(220);
        buildGroups();
        content.setFitToWidth(true);
        content.getStyleClass().add("settings-content");
        // Figma, Telas, Configurações: a panel with no frame of the system, the name on top of the
        // categories, and the title of the page with an x on the right.
        Label name = new Label("Configurações");
        name.getStyleClass().add("settings-name");
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(name);
        name.setMaxWidth(Double.MAX_VALUE);
        VBox side = new VBox(4, name, sideScroll);
        VBox.setVgrow(sideScroll, javafx.scene.layout.Priority.ALWAYS);
        side.getStyleClass().add("settings-side");
        pageTitle.getStyleClass().add("settings-title");
        javafx.scene.control.Button close = new javafx.scene.control.Button(null,
                io.github.luanfrombrazil.kvasir.ui.Icons.icon("close", 14));
        close.getStyleClass().addAll("icon-button", "settings-close");
        close.setFocusTraversable(false);
        close.setOnAction(e -> stage.hide());
        javafx.scene.layout.Pane space = new javafx.scene.layout.Pane();
        javafx.scene.layout.HBox.setHgrow(space, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox head = new javafx.scene.layout.HBox(8, pageTitle, space, close);
        head.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        head.getStyleClass().add("settings-head");
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(head);
        BorderPane main = new BorderPane(content);
        main.setTop(head);
        main.getStyleClass().add("settings-main");
        BorderPane root = new BorderPane(main);
        root.setLeft(side);
        root.getStyleClass().add("settings-window");
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.setArcWidth(20);
        clip.setArcHeight(20);
        clip.widthProperty().bind(root.widthProperty());
        clip.heightProperty().bind(root.heightProperty());
        root.setClip(clip);
        io.github.luanfrombrazil.kvasir.ui.FormTab.install(root);
        Scene scene = new Scene(root, 1040, 716, javafx.scene.paint.Color.TRANSPARENT);
        scene.getStylesheets().addAll(stylesheets);
        scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                e.consume();
                stage.hide();
            }
        });
        io.github.luanfrombrazil.kvasir.ui.PopupGuard.install(scene);
        stage.initStyle(javafx.stage.StageStyle.TRANSPARENT);
        stage.initOwner(owner);
        stage.setTitle("Configurações");
        stage.setScene(scene);
        if (owner != null) {
            stage.setOnShown(e -> {
                stage.setX(owner.getX() + (owner.getWidth() - stage.getWidth()) / 2);
                stage.setY(owner.getY() + (owner.getHeight() - stage.getHeight()) / 2);
            });
        }
    }

    /** The title of the page shown, next to the x. */
    private final Label pageTitle = new Label();

    /** The icon of each category (Figma, Telas, Configurações). */
    private static final Map<String, String> ICONS = Map.ofEntries(Map.entry(GENERAL, "sliders"),
            Map.entry(STATES, "tag"), Map.entry(EDITOR, "pencil"), Map.entry(ACTIONS, "command"),
Map.entry(DEFAULT_VIEW, "eye"), Map.entry(GRAPH, "graph"), Map.entry(CALENDAR, "calendar"), Map.entry(FLASHCARDS, "deck"),
            Map.entry(FOCUS, "tomato"), Map.entry(LIBRARY, "book"), Map.entry(APPEARANCE, "theater"),
            Map.entry(GIT, "git-branch"), Map.entry(NOTICES, "alert"), Map.entry(AI, "bulb"));

    /** Shows the window at that category, or brings it to the front there when it is open. */
    void show(String category) {
        select(category);
        stage.show();
        stage.toFront();
    }

    /** Chooses that category, or the first one when it is not in the list, and shows its page. */
    void select(String category) {
        buildGroups();
        List<String> listed = listed();
        String chosen = listed.contains(category) ? category : listed.getFirst();
        selected = chosen;
        for (ListView<String> list : lists) {
            if (list.getItems().contains(chosen)) {
                list.getSelectionModel().select(chosen);
            }
        }
        showPage(chosen);
    }

    /** Builds the page that is showing again, after something changed outside the window. */
    void refresh() {
        if (stage.isShowing()) {
            showPage(selected);
        }
    }

    /** Builds the list again, after a module was turned on or off, and stays on the same page. */
    void categoriesChanged() {
        if (stage.isShowing()) {
            select(selected);
        }
    }

    /** The categories in the list now, in their order. */
    List<String> listed() {
        return CATEGORIES.stream().filter(c -> pages.containsKey(c) && shown.test(c)).toList();
    }

    /** For tests: the titles of the groups in the list, and the category that is showing. */
    List<String> groupTitles() {
        return groups.getChildren().stream().filter(n -> n.getStyleClass().contains("settings-group-title"))
                .map(n -> ((Label) n).getText()).toList();
    }

    String selected() {
        return selected;
    }

    /** The groups on the left: each title, the trilha to choose in its group, and the categories. */
    private void buildGroups() {
        groups.getChildren().clear();
        lists.clear();
        List<String> listed = listed();
        for (Group group : GROUPS) {
            List<String> items = group.categories().stream().filter(listed::contains).toList();
            if (items.isEmpty()) {
                continue;
            }
            Label title = new Label(group.title());
            title.getStyleClass().add("settings-group-title");
            title.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("first"), groups.getChildren().isEmpty());
            groups.getChildren().add(title);
            if (group == TRACK && trackChoice != null) {
                Node choice = trackChoice.get();
                if (choice != null) {
                    javafx.scene.layout.HBox box = new javafx.scene.layout.HBox(choice);
                    box.getStyleClass().add("settings-track-choice");
                    groups.getChildren().add(box);
                }
            }
            groups.getChildren().add(list(items));
        }
    }

    private ListView<String> list(List<String> items) {
        ListView<String> list = new ListView<>();
        list.getItems().setAll(items);
        list.getStyleClass().add("settings-categories");
        list.setFixedCellSize(CELL);
        list.setPrefHeight(items.size() * CELL + 2);
        list.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        list.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        list.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setGraphic(empty ? null : io.github.luanfrombrazil.kvasir.ui.Icons.icon(ICONS.getOrDefault(item, "square"), 14));
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (now == null || now.equals(selected)) {
                return;
            }
            selected = now;
            for (ListView<String> other : lists) {
                if (other != list) {
                    other.getSelectionModel().clearSelection();
                }
            }
            showPage(now);
        });
        lists.add(list);
        return list;
    }

    void hide() {
        stage.hide();
    }

    /** For tests: the window's scene, to take a picture of it. */
    Scene scene() {
        return stage.getScene();
    }

    boolean isShowing() {
        return stage.isShowing();
    }

    private void showPage(String category) {
        if (category == null || !pages.containsKey(category)) {
            return;
        }
        pageTitle.setText(category);
        VBox page = new VBox(12, pages.get(category).get());
        page.setPadding(new Insets(4, 30, 24, 30));
        content.setContent(page);
        content.setVvalue(0);
    }
}

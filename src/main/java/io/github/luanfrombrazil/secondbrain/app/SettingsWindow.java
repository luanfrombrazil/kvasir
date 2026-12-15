package io.github.luanfrombrazil.secondbrain.app;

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
import java.util.function.Supplier;

/**
 * Configurações in a window of its own (modelagem 5.10): the categories on the left and the
 * chosen one on the right. Each page is built again when it is chosen, so it always shows what
 * is saved now.
 */
final class SettingsWindow {

    static final String GENERAL = "Geral";
    static final String TYPES = "Tipos de card";
    static final String STATES = "Estados e seleções";
    static final String LATEX = "LaTeX";
    static final String EDITOR = "Editor";
    static final String DEFAULT_VIEW = "Visualização padrão";
    static final String GRAPH = "Grafo";
    static final String CALENDAR = "Calendário";
    static final String FLASHCARDS = "Flashcards";
    static final String MODULES = "Módulos";
    static final String LIBRARY = "Biblioteca";
    static final String APPEARANCE = "Aparência";
    static final String SHORTCUTS = "Atalhos";

    /** The categories, in the order of the modelagem. */
    static final List<String> CATEGORIES = List.of(GENERAL, TYPES, STATES, LATEX, EDITOR, DEFAULT_VIEW, GRAPH,
            CALENDAR, FLASHCARDS, MODULES, LIBRARY, APPEARANCE, SHORTCUTS);

    private final Stage stage = new Stage();
    private final ListView<String> categories = new ListView<>();
    private final ScrollPane content = new ScrollPane();
    private final Map<String, Supplier<Node>> pages;

    /** @param pages what each category shows, by its name; a category without a page is left out */
    SettingsWindow(Window owner, List<String> stylesheets, Map<String, Supplier<Node>> pages) {
        this.pages = new LinkedHashMap<>(pages);
        categories.getItems().setAll(CATEGORIES.stream().filter(pages::containsKey).toList());
        categories.getStyleClass().add("settings-categories");
        categories.setPrefWidth(220);
        categories.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setGraphic(empty ? null : io.github.luanfrombrazil.secondbrain.ui.Icons.icon(ICONS.getOrDefault(item, "square"), 14));
            }
        });
        categories.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> showPage(now));
        content.setFitToWidth(true);
        content.getStyleClass().add("settings-content");
        // Figma, Telas, Configurações: a panel with no frame of the system, the name on top of the
        // categories, and the title of the page with an x on the right.
        Label name = new Label("Configurações");
        name.getStyleClass().add("settings-name");
        io.github.luanfrombrazil.secondbrain.ui.WindowFrame.makeDraggable(name);
        name.setMaxWidth(Double.MAX_VALUE);
        VBox side = new VBox(4, name, categories);
        VBox.setVgrow(categories, javafx.scene.layout.Priority.ALWAYS);
        side.getStyleClass().add("settings-side");
        pageTitle.getStyleClass().add("settings-title");
        javafx.scene.control.Button close = new javafx.scene.control.Button(null,
                io.github.luanfrombrazil.secondbrain.ui.Icons.icon("close", 14));
        close.getStyleClass().addAll("icon-button", "settings-close");
        close.setFocusTraversable(false);
        close.setOnAction(e -> stage.hide());
        javafx.scene.layout.Pane space = new javafx.scene.layout.Pane();
        javafx.scene.layout.HBox.setHgrow(space, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox head = new javafx.scene.layout.HBox(8, pageTitle, space, close);
        head.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        head.getStyleClass().add("settings-head");
        io.github.luanfrombrazil.secondbrain.ui.WindowFrame.makeDraggable(head);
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
        io.github.luanfrombrazil.secondbrain.ui.FormTab.install(root);
        Scene scene = new Scene(root, 1040, 716, javafx.scene.paint.Color.TRANSPARENT);
        scene.getStylesheets().addAll(stylesheets);
        scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                e.consume();
                stage.hide();
            }
        });
        io.github.luanfrombrazil.secondbrain.ui.PopupGuard.install(scene);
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
            Map.entry(TYPES, "card"), Map.entry(STATES, "tag"), Map.entry(LATEX, "latex"), Map.entry(EDITOR, "pencil"),
            Map.entry(DEFAULT_VIEW, "eye"), Map.entry(GRAPH, "graph"), Map.entry(CALENDAR, "calendar"), Map.entry(FLASHCARDS, "deck"),
            Map.entry(MODULES, "layers"), Map.entry(LIBRARY, "book"), Map.entry(APPEARANCE, "theater"),
            Map.entry(SHORTCUTS, "command"));

    /** Shows the window at that category, or brings it to the front there when it is open. */
    void show(String category) {
        String chosen = pages.containsKey(category) ? category : categories.getItems().getFirst();
        if (chosen.equals(categories.getSelectionModel().getSelectedItem())) {
            showPage(chosen);
        } else {
            categories.getSelectionModel().select(chosen);
        }
        stage.show();
        stage.toFront();
    }

    /** Builds the page that is showing again, after something changed outside the window. */
    void refresh() {
        if (stage.isShowing()) {
            showPage(categories.getSelectionModel().getSelectedItem());
        }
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
        if (category == null) {
            return;
        }
        pageTitle.setText(category);
        VBox page = new VBox(12, pages.get(category).get());
        page.setPadding(new Insets(4, 30, 24, 30));
        content.setContent(page);
        content.setVvalue(0);
    }
}

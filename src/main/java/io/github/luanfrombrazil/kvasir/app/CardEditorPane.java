package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The card's editor (5.8), as in the Telas v2: the state stripe and the title on top, chips for the
 * type, the state and the selections, a section for each kind of property, and at the bottom
 * Excluir card. It saves as the user types; the X or Esc closes it.
 */
final class CardEditorPane extends BorderPane {

    /** What the panel asks of the main screen. */
    interface Host {
        void edited();

        /** The tracks a card of the inbox can go to; none for a card that already has one. */
        default List<Track> moveTargets() {
            return List.of();
        }

        default void moveTo(Track track) {
        }

        void showError(IOException error);

        void close();

        void openInnerGraph(Card card);

        void openNote(Card card);

        /** Excluir card; the main screen asks nothing, since the deletion can be undone. */
        default void delete(Card card) {
        }

        /** A link of the card, such as a video: it opens in the browser. */
        default void openLink(String url) {
        }

        /** The thumbnail of a video in the cache, or null when it is not there. */
        default java.nio.file.Path videoThumbnail(String file) {
            return null;
        }

        /** A video was pasted: its title, channel, date and thumbnail are fetched. */
        default void fetchVideos(Card card) {
        }

        /** A repository was pasted: its data is fetched (D-109). */
        default void fetchRepository(Card card) {
        }

        /** The works of the Biblioteca that a card may cite. */
        default List<io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work> libraryWorks() {
            return List.of();
        }

        /** Whether the work's file is still in the Biblioteca; a missing one shows as a ghost. */
        default boolean workFound(String key) {
            return true;
        }

        /** Buscar livro, for this card, with what was typed. */
        default void searchLibrary(Card card, String text) {
        }

        /** A work of the bibliography: it opens in the reader. */
        default void openWork(String key) {
        }

        /** One of the card's videos or books was opened: a card without tasks is started by it. */
        default void cardUsed(Card card) {
        }

        /** For a key of the bibliography: whether it is read to the end, or null when it is not in the Biblioteca. */
        default java.util.function.Function<String, Boolean> bookRead() {
            return key -> null;
        }
    }

    interface Change {
        void run() throws IOException;
    }

    /** An entry of a combo box that may also mean "none". */
    record Choice(String id, String name, Color color) {
        Choice(String id, String name) {
            this(id, name, null);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** The shapes the user may give a card or a type (D-82, D-105); deck, flashcard and file belong to the app. */
    /** In the order of {@link NoteColor}. */
    private static final List<String> NOTE_COLOR_NAMES = List.of("Amarelo", "Rosa", "Verde", "Azul", "Lilás");

    private static final String NONE = "—";
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** The repetitions the editor offers; any other RRULE written by hand is kept as it is. */
    static final List<Choice> REPEATS = List.of(new Choice(null, "Não repete"),
            new Choice("FREQ=DAILY", "Todo dia"), new Choice("FREQ=WEEKLY", "Toda semana"),
            new Choice("FREQ=MONTHLY", "Todo mês"), new Choice("FREQ=YEARLY", "Todo ano"));

    final LevelEditor editor;
    final Card card;
    final Host host;
    final VBox box = new VBox();
    private final Region stripe = new Region();
    private TextField titleField;

    /** A card just created: the title is ready to be typed over. */
    void focusTitle() {
        javafx.application.Platform.runLater(() -> {
            titleField.requestFocus();
            titleField.selectAll();
        });
    }

    /** The date whose fields are open for editing, or null. */
    String editingDate;

    CardEditorPane(LevelEditor editor, Card card, Host host) {
        this.editor = editor;
        this.card = card;
        this.host = host;
        io.github.luanfrombrazil.kvasir.ui.FormTab.install(this);
        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("card-editor-scroll");
        stripe.setMinHeight(4);
        stripe.setPrefHeight(4);
        setTop(stripe);
        setCenter(scroll);
        setBottom(footer());
        setPrefWidth(320);
        setMinWidth(320);
        getStyleClass().add("card-editor");
        // Esc closes the panel, as the × does; everything was already saved.
        addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (Shortcuts.matches(Shortcuts.CLOSE_EDITOR, e)) {
                host.close();
                e.consume();
            }
        });
        refresh();
    }

    Card card() {
        return card;
    }

    /** Draws everything again from the card: only the properties the card has show up. */
    void refresh() {
        box.getChildren().clear();
        Track track = editor.track();
        stripe.setStyle("-fx-background-color: " + Palette.hex(TrackGraphBridge.color(track, card)) + ";");
        // Every field shows, empty or not; the card only gains a property once its field is filled.
        box.getChildren().add(header(track));
        for (String key : sectionOrder(TrackGraphBridge.shape(track, card))) {
            box.getChildren().add(collapsible(sections.get(key).draw(), key));
        }
    }

    /** The sections in the order the shape cares about: what the shape shows first, then the rest as usual. */
    static List<String> sectionOrder(CardShape shape) {
        List<String> order = new ArrayList<>(List.of("tasks", "dates", "bibliography", "videos", "repository", "text"));
        String first = switch (shape) {
            case VIDEO -> "videos";
            case PROJECT -> "repository";
            case TASK -> "dates";
            case NOTE -> "text";
            default -> null;
        };
        if (first != null) {
            order.remove(first);
            order.addFirst(first);
        }
        return order;
    }

    /** The sections folded with their ^, kept while the panel is open. */
    final java.util.Set<String> folded = new java.util.HashSet<>();

    /** Puts the ^ at the end of the section's heading: it folds the section down to the heading, and opens it again. */
    private Node collapsible(Node node, String key) {
        VBox section = (VBox) node;
        HBox head = (HBox) section.getChildren().getFirst();
        boolean closed = folded.contains(key);
        Button toggle = iconButton(closed ? "chevron-down" : "chevron-up", closed ? "Abrir" : "Recolher");
        toggle.getStyleClass().add("section-add");
        toggle.setOnAction(e -> {
            if (!folded.remove(key)) {
                folded.add(key);
            }
            refresh();
        });
        head.getChildren().add(toggle);
        for (int i = 1; i < section.getChildren().size(); i++) {
            section.getChildren().get(i).setVisible(!closed);
            section.getChildren().get(i).setManaged(!closed);
        }
        return section;
    }

    private Node header(Track track) {
        TextField title = new TextField(card.title());
        titleField = title;
        title.getStyleClass().add("card-title-field");
        commitOnEnterOrLeave(title, text -> {
            if (!text.isBlank() && !text.equals(card.title())) {
                apply(() -> editor.setTitle(card, text.strip()));
            }
        });
        HBox.setHgrow(title, Priority.ALWAYS);
        Button note = iconButton("document", "Abrir a nota");
        note.setOnAction(e -> host.openNote(card));
        Button inner = iconButton("maximize", "Grafo interno");
        inner.setOnAction(e -> host.openInnerGraph(card));
        Button close = iconButton("close", "Fechar (Esc)");
        close.setOnAction(e -> host.close());
        HBox top = new HBox(4, title, note, close);
        // Only a Módulo has an inner graph to open; the card menu still creates one, and the card becomes a Módulo.
        if (TrackGraphBridge.shape(track, card) == io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER) {
            top.getChildren().add(2, inner);
        }
        top.setAlignment(Pos.TOP_LEFT);

        // Every chip shows, with the selection's name when it is empty.
        FlowPane chips = new FlowPane(8, 8);
        List<Track> targets = host.moveTargets();
        if (!targets.isEmpty()) {
            List<Choice> places = new ArrayList<>(List.of(new Choice(null, "Mover para trilha")));
            targets.forEach(target -> places.add(new Choice(target.id(), target.name())));
            chips.getChildren().add(chip(places, null, id -> targets.stream().filter(t -> t.id().equals(id)).findFirst()
                    .ifPresent(target -> javafx.application.Platform.runLater(() -> host.moveTo(target)))));
        }
        // The type is not chosen here: it is changed from the card's menu (D-117).
        CardShape shape = TrackGraphBridge.shape(track, card);
        if (shape == CardShape.NOTE) {
            chips.getChildren().add(notePalette());
        }
        // No state chip: the state is the stripe on top, and it changes on the kanban.
        for (Selection selection : track.selections()) {
            String current = selectionOf(selection);
            List<Choice> options = new ArrayList<>(List.of(new Choice(null, selection.name() + ": —")));
            selection.options().forEach(option ->
                    options.add(new Choice(option.id(), selection.name() + ": " + option.name())));
            chips.getChildren().add(chip(options, current,
                    id -> apply(() -> editor.setSelection(card, selection.id(), id))));
        }

        VBox header = new VBox(14, top);
        if (!chips.getChildren().isEmpty()) {
            header.getChildren().add(chips);
        }
        header.getStyleClass().add("editor-header");
        return header;
    }

    /** The note's colors and "no color", as dots; the chosen one has a ring. */
    private Node notePalette() {
        HBox palette = new HBox(2);
        palette.setAlignment(Pos.CENTER_LEFT);
        List<NoteColor> colors = new ArrayList<>(Arrays.asList(NoteColor.values()));
        colors.add(null);
        for (NoteColor color : colors) {
            Circle dot = new Circle(6, color == null ? Palette.TEXT_2 : Color.web(color.hex()));
            if (color == card.noteColor()) {
                dot.setStroke(Palette.TEXT);
                dot.setStrokeWidth(2);
            }
            Button button = new Button();
            button.setGraphic(dot);
            button.getStyleClass().add("icon-button");
            String name = color == null ? "Sem cor" : NOTE_COLOR_NAMES.get(color.ordinal());
            button.setTooltip(new Tooltip(name));
            button.setAccessibleText(name);
            button.setOnAction(e -> apply(() -> editor.setNoteColor(card, color)));
            palette.getChildren().add(button);
        }
        return palette;
    }

    private String selectionOf(Selection selection) {
        return card.properties().stream()
                .filter(p -> p instanceof SelectionProperty s && s.selectionId().equals(selection.id()))
                .map(p -> ((SelectionProperty) p).optionId()).findFirst().orElse(null);
    }

    // Each kind of property draws its own section (A4).
    final DatesSection dates = new DatesSection(this);
    final TasksSection tasks = new TasksSection(this);
    final TextSection texts = new TextSection(this);
    final VideosSection videos = new VideosSection(this);
    final RepositorySection repository = new RepositorySection(this);
    final BibliographySection bibliography = new BibliographySection(this);
    private final Map<String, PropertySection> sections = java.util.stream.Stream
            .of(tasks, dates, bibliography, videos, repository, texts)
            .collect(java.util.stream.Collectors.toMap(PropertySection::key, section -> section));

    /** The name of the card's plain text, the one field at the end of the editor. */
    static final String TEXT = "Texto";

    private Node footer() {
        // Only the red bin; its name shows under the mouse.
        Button delete = new Button();
        delete.setGraphic(Icons.icon("trash", 16, Palette.BLOCKED));
        delete.getStyleClass().addAll("icon-button", "danger-button");
        delete.setTooltip(new Tooltip("Excluir card"));
        delete.setAccessibleText("Excluir card");
        delete.setOnAction(e -> host.delete(card));
        // No Pronto: everything is saved as it is typed, and the × or Esc closes the panel.
        HBox footer = new HBox(8, delete);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getStyleClass().add("editor-footer");
        return footer;
    }

    /** A titled block with a line above it; the count sits at the right of the title. */
    static VBox section(String title, String count) {
        Label name = new Label(title);
        name.getStyleClass().add("section-title");
        Label number = new Label(count);
        number.getStyleClass().add("progress-count");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox head = new HBox(8, name, space, number);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox section = new VBox(4, head);
        section.getStyleClass().add("editor-section");
        return section;
    }

    static Node progressBar(double value) {
        Region track = new Region();
        track.getStyleClass().add("kanban-progress-track");
        Region fill = new Region();
        fill.getStyleClass().add("kanban-progress-fill");
        StackPane bar = new StackPane(track, fill);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPrefWidth(80);
        bar.setMaxWidth(80);
        bar.setMinHeight(4);
        bar.setMaxHeight(4);
        fill.maxWidthProperty().bind(bar.widthProperty().multiply(Math.clamp(value, 0, 1)));
        return bar;
    }

    /** A chip that opens its options; the state shows its color. */
    private ComboBox<Choice> chip(List<Choice> choices, String currentId, Consumer<String> onChange) {
        ComboBox<Choice> chip = combo(choices, currentId, onChange);
        chip.getStyleClass().add("chip");
        chip.setMaxWidth(Region.USE_PREF_SIZE);
        chip.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Choice item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
                setGraphic(empty || item == null || item.color() == null ? null : new Circle(4, item.color()));
            }
        });
        return chip;
    }

    ComboBox<Choice> combo(List<Choice> choices, String currentId, Consumer<String> onChange) {
        ComboBox<Choice> combo = new ComboBox<>();
        combo.getItems().addAll(choices);
        combo.setValue(choices.stream().filter(c -> Objects.equals(c.id(), currentId)).findFirst()
                .orElse(choices.getFirst()));
        combo.setOnAction(e -> onChange.accept(combo.getValue().id()));
        return combo;
    }

    private static Button iconButton(String icon, String tip) {
        Button button = new Button();
        button.setGraphic(Icons.icon(icon, 16));
        button.getStyleClass().add("icon-button");
        button.setTooltip(new Tooltip(tip));
        button.setAccessibleText(tip);
        return button;
    }

    /** The × at the end of a row, shown when the mouse is over the row. */
    static Button removeButton(Runnable remove) {
        Button button = new Button();
        button.setGraphic(Icons.icon("close", 12));
        button.getStyleClass().addAll("icon-button", "row-remove");
        button.setTooltip(new Tooltip("Remover"));
        button.setOnAction(e -> {
            remove.run();
            e.consume();
        });
        return button;
    }

    static Button addButton(String text) {
        Button button = new Button(text, Icons.icon("plus", 14));
        button.getStyleClass().add("add-button");
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    /** "+ Adicionar..." that turns into a field: Enter adds, Esc gives up. */
    /** The field inside an add box, named so Adicionar › can put the keyboard in it. */
    static Node withId(String id, Node box) {
        ((StackPane) box).getChildren().getFirst().setId(id);
        return box;
    }

    /**
     * Adicionar › Data, Bibliografia or Vídeo: the section opens and its field takes the keyboard;
     * a date is added on the day, open for editing.
     */
    void focusSection(String key) {
        if (key.startsWith("dates:")) {
            // Editar data…, from the calendar: that date open.
            editingDate = key.substring("dates:".length());
            key = "dates";
        } else if ("dates".equals(key)) {
            // Adicionar › Data: the same as "+ Adicionar data", the calendar open for the day.
            dates.pickNewDate();
            scrollTo("#dates-new");
            return;
        }
        String section = key;
        folded.remove(section);
        refresh();
        javafx.application.Platform.runLater(() -> {
            Node field = box.lookup("#" + section + "-field");
            if (field != null) {
                field.requestFocus();
            }
        });
        scrollTo("#" + section + "-field");
    }

    /** Scrolls the panel so the node is in view, once laid out. */
    private void scrollTo(String selector) {
        javafx.application.Platform.runLater(() -> {
            Node field = box.lookup(selector);
            if (field != null && getCenter() instanceof ScrollPane scroll) {
                double height = box.getBoundsInLocal().getHeight() - scroll.getViewportBounds().getHeight();
                if (height > 0) {
                    double y = box.sceneToLocal(field.localToScene(0, 0)).getY();
                    scroll.setVvalue(Math.clamp(y / height, 0, 1));
                }
            }
        });
    }

    Node addField(String prompt, Consumer<String> onSubmit) {
        TextField field = new TextField();
        field.setPromptText(prompt);
        field.getStyleClass().add("add-field");
        field.setOnAction(e -> {
            String text = field.getText().strip();
            if (!text.isEmpty()) {
                onSubmit.accept(text);
                // The panel is drawn again: the new field keeps the keyboard, for the next one.
                String id = field.getId();
                if (id != null) {
                    javafx.application.Platform.runLater(() -> {
                        if (this.box.lookup("#" + id) instanceof TextField next) {
                            next.requestFocus();
                        }
                    });
                }
            }
        });
        Node plus = Icons.icon("plus", 14);
        StackPane box = new StackPane(field, plus);
        StackPane.setAlignment(plus, Pos.CENTER_LEFT);
        StackPane.setMargin(plus, new Insets(0, 0, 0, 2));
        return box;
    }

    void commitOnEnterOrLeave(TextField field, Consumer<String> onCommit) {
        field.setOnAction(e -> onCommit.accept(field.getText()));
        commitOnLeave(field, () -> onCommit.accept(field.getText()));
    }

    /** The commit of the field being typed in, run by {@link #saveNow()} when the panel goes to another card. */
    private Runnable pendingCommit;

    /** Commits when the field loses the focus, or earlier by {@link #saveNow()}, but only once. */
    void commitOnLeave(javafx.scene.control.TextInputControl field, Runnable commit) {
        boolean[] saved = {false};
        Runnable once = () -> {
            if (!saved[0]) {
                saved[0] = true;
                commit.run();
            }
        };
        field.focusedProperty().addListener((o, was, focused) -> {
            if (focused) {
                saved[0] = false;
                pendingCommit = once;
            } else {
                if (pendingCommit == once) {
                    pendingCommit = null;
                }
                once.run();
            }
        });
    }

    /** Saves what is being typed in the panel right now, before it shows another card. */
    void saveNow() {
        Runnable commit = pendingCommit;
        pendingCommit = null;
        if (commit != null) {
            commit.run();
        }
    }

    void apply(Change change) {
        try {
            change.run();
            host.edited();
        } catch (IOException e) {
            host.showError(e);
        }
    }
}

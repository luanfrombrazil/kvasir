package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.shell.Shortcuts;
import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.card.CardShape;
import io.github.luanfrombrazil.secondbrain.card.CardType;
import io.github.luanfrombrazil.secondbrain.card.NoteColor;
import io.github.luanfrombrazil.secondbrain.property.AlarmText;
import io.github.luanfrombrazil.secondbrain.property.DateProperty;
import io.github.luanfrombrazil.secondbrain.property.ProgressProperty;
import io.github.luanfrombrazil.secondbrain.property.Property;
import io.github.luanfrombrazil.secondbrain.property.SelectionProperty;
import io.github.luanfrombrazil.secondbrain.property.StateProperty;
import io.github.luanfrombrazil.secondbrain.property.TasksProperty;
import io.github.luanfrombrazil.secondbrain.property.TextProperty;
import io.github.luanfrombrazil.secondbrain.track.Selection;
import io.github.luanfrombrazil.secondbrain.track.StateOption;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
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

        /** Editar tipos…: the presets of the cards of the track. */
        default void editTypes() {
        }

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
        default List<io.github.luanfrombrazil.secondbrain.property.BibliographyProperty.Work> libraryWorks() {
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
    }

    private interface Change {
        void run() throws IOException;
    }

    /** An entry of a combo box that may also mean "none". */
    private record Choice(String id, String name, Color color) {
        Choice(String id, String name) {
            this(id, name, null);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** The shapes the user may give a card or a type (D-82, D-105); deck, flashcard and file belong to the app. */
    private static final List<Choice> SHAPES = List.of(new Choice("container", "Forma: Módulo"),
            new Choice("topic", "Forma: Assunto"), new Choice("task", "Forma: Atividade"),
            new Choice("note", "Forma: Nota"), new Choice("video", "Forma: Vídeo"));
    /** In the order of {@link NoteColor}. */
    private static final List<String> NOTE_COLOR_NAMES = List.of("Amarelo", "Rosa", "Verde", "Azul", "Lilás");

    private static final String NONE = "—";
    /** The item of the type chip that creates a type. */
    private static final String NEW_TYPE = "secondbrain:new-type";
    private static final String EDIT_TYPES = "secondbrain.edit-types";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** The repetitions the editor offers; any other RRULE written by hand is kept as it is. */
    private static final List<Choice> REPEATS = List.of(new Choice(null, "Não repete"),
            new Choice("FREQ=DAILY", "Todo dia"), new Choice("FREQ=WEEKLY", "Toda semana"),
            new Choice("FREQ=MONTHLY", "Todo mês"), new Choice("FREQ=YEARLY", "Todo ano"));

    private final LevelEditor editor;
    private final Card card;
    private final Host host;
    private final VBox box = new VBox();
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
    private String editingDate;

    CardEditorPane(LevelEditor editor, Card card, Host host) {
        this.editor = editor;
        this.card = card;
        this.host = host;
        io.github.luanfrombrazil.secondbrain.ui.FormTab.install(this);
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
        stripe.setStyle("-fx-background-color: " + web(TrackGraphBridge.color(track, card)) + ";");
        // Every field shows, empty or not; the card only gains a property once its field is filled.
        box.getChildren().add(header(track));
        box.getChildren().add(collapsible(tasksSection(), "tasks"));
        box.getChildren().add(collapsible(datesSection(), "dates"));
        box.getChildren().add(collapsible(bibliographySection(), "bibliography"));
        box.getChildren().add(collapsible(videosSection(), "videos"));
        box.getChildren().add(collapsible(repositorySection(), "repository"));
        box.getChildren().add(collapsible(propertiesSection(track), "text"));
    }

    /** The sections folded with their ^, kept while the panel is open. */
    private final java.util.Set<String> folded = new java.util.HashSet<>();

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
        if (TrackGraphBridge.shape(track, card) == io.github.luanfrombrazil.secondbrain.card.CardShape.CONTAINER) {
            top.getChildren().add(2, inner);
        }
        top.setAlignment(Pos.TOP_LEFT);

        // Every chip shows, with "Sem tipo" or the selection's name when it is empty.
        FlowPane chips = new FlowPane(8, 8);
        List<Choice> types = new ArrayList<>(List.of(new Choice(null, "Sem tipo")));
        track.types().forEach(type -> types.add(new Choice(type.id(), type.name())));
        types.add(new Choice(NEW_TYPE, "Novo tipo…"));
        types.add(new Choice(EDIT_TYPES, "Editar tipos…"));
        Node[] typeChip = new Node[1];
        typeChip[0] = chip(types, card.typeId(), id -> {
            if (EDIT_TYPES.equals(id)) {
                refresh();
                host.editTypes();
            } else if (NEW_TYPE.equals(id)) {
                // The name is typed where the chip was, without a dialog.
                javafx.application.Platform.runLater(() -> {
                    int at = chips.getChildren().indexOf(typeChip[0]);
                    if (at < 0) {
                        return;
                    }
                    TextField name = io.github.luanfrombrazil.secondbrain.ui.InlineName.field("Nome do tipo",
                            typed -> apply(() -> {
                                CardType created = editor.createType(typed);
                                editor.setType(card, created.id());
                            }), this::refresh);
                    name.setPrefColumnCount(12);
                    chips.getChildren().set(at, name);
                });
            } else {
                apply(() -> editor.setType(card, id));
            }
        });
        // The type chip shows the type's icon before its name.
        java.util.Map<String, String> typeIcons = new java.util.HashMap<>();
        track.types().forEach(type -> typeIcons.put(type.id(), type.shownIcon()));
        if (typeChip[0] instanceof ComboBox<?> combo) {
            @SuppressWarnings("unchecked")
            ComboBox<Choice> typeCombo = (ComboBox<Choice>) combo;
            typeCombo.setButtonCell(new ListCell<>() {
                @Override
                protected void updateItem(Choice item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty || item == null ? null : item.name());
                    String icon = empty || item == null ? null : typeIcons.get(item.id());
                    setGraphic(icon == null ? null : io.github.luanfrombrazil.secondbrain.ui.Icons.icon(icon, 14));
                }
            });
        }
        List<Track> targets = host.moveTargets();
        if (!targets.isEmpty()) {
            List<Choice> places = new ArrayList<>(List.of(new Choice(null, "Mover para trilha")));
            targets.forEach(target -> places.add(new Choice(target.id(), target.name())));
            chips.getChildren().add(chip(places, null, id -> targets.stream().filter(t -> t.id().equals(id)).findFirst()
                    .ifPresent(target -> javafx.application.Platform.runLater(() -> host.moveTo(target)))));
        }
        chips.getChildren().add(typeChip[0]);
        // The shape is the card's own (D-105): the chip changes this card alone. A card with an
        // inner graph is always a Módulo, and the chip offers nothing else while the graph is there.
        CardShape shape = TrackGraphBridge.shape(track, card);
        if (card.innerCards().isEmpty()) {
            // Only the shapes the card can have (D-111): Vídeo waits for a video.
            chips.getChildren().add(chip(SHAPES.stream().filter(c -> c.id().equals(shape.key())
                            || ShapeRules.allowed(card, CardShape.fromKey(c.id()))).toList(),
                    shape.key(),
                    key -> apply(() -> editor.setShape(card, CardShape.fromKey(key)))));
        } else {
            ComboBox<Choice> module = chip(SHAPES.subList(0, 1), CardShape.CONTAINER.key(), key -> {
            });
            module.setDisable(true);
            chips.getChildren().add(module);
        }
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
            Circle dot = new Circle(6, color == null ? Color.web("#9da0a8") : Color.web(color.hex()));
            if (color == card.noteColor()) {
                dot.setStroke(Color.web("#dfe1e5"));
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

    /** Each date has a name, a day and an optional time (5.8); a click on it opens its fields. */
    private Node datesSection() {
        List<DateProperty> dates = card.properties().stream()
                .filter(DateProperty.class::isInstance).map(DateProperty.class::cast).toList();
        VBox section = section("Datas", dates.isEmpty() ? "" : String.valueOf(dates.size()));
        for (DateProperty date : dates) {
            Label name = new Label(date.name().isBlank() ? "Data" : date.name());
            name.getStyleClass().add("row-title");
            String when = io.github.luanfrombrazil.secondbrain.property.DateText.describe(date);
            Label detail = new Label(when);
            detail.getStyleClass().add("row-detail");
            detail.setWrapText(true);
            VBox text = new VBox(1, name, detail);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button remove = removeButton(() -> apply(() -> editor.removeDate(card, date.uid())));
            HBox row = new HBox(10, Icons.icon("calendar", 16), text, remove);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            row.setOnMouseClicked(e -> {
                editingDate = date.uid().equals(editingDate) ? null : date.uid();
                refresh();
            });
            section.getChildren().add(row);
            if (date.uid().equals(editingDate)) {
                section.getChildren().add(dateFields(date));
            }
        }
        if (pickingDate) {
            section.getChildren().add(newDatePicker());
        } else {
            Button add = addButton("Adicionar data");
            add.setOnAction(e -> pickNewDate());
            section.getChildren().add(add);
        }
        return section;
    }

    /** "+ Adicionar data" became the calendar to pick the day of the new date. */
    private boolean pickingDate;

    /**
     * A new date starts by its day (minimum clicks): the calendar opens at once, the day picked
     * makes the date and puts the keyboard in its name; closed with no day, no date is made.
     */
    private void pickNewDate() {
        pickingDate = true;
        folded.remove("dates");
        refresh();
        javafx.application.Platform.runLater(() -> {
            if (box.lookup("#dates-new") instanceof DatePicker picker && picker.getScene() != null
                    && picker.getScene().getWindow() != null && picker.getScene().getWindow().isShowing()) {
                picker.requestFocus();
                picker.show();
            }
        });
    }

    private DatePicker newDatePicker() {
        DatePicker picker = new DatePicker();
        picker.setId("dates-new");
        picker.setPromptText("Dia da data");
        picker.setMaxWidth(Double.MAX_VALUE);
        picker.setOnAction(e -> {
            if (picker.getValue() != null && pickingDate) {
                picker.hide();
                pickingDate = false;
                DateProperty date = DateProperty.onDay("Data", picker.getValue());
                editingDate = date.uid();
                apply(() -> editor.addDate(card, date));
                refresh();
                focusDateName();
            }
        });
        picker.setOnHidden(e -> javafx.application.Platform.runLater(() -> {
            if (pickingDate && picker.getValue() == null) {
                pickingDate = false;
                refresh();
            }
        }));
        picker.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE && !picker.isShowing()) {
                pickingDate = false;
                refresh();
                e.consume();
            }
        });
        return picker;
    }

    /** The name of the date being edited takes the keyboard, all selected, to be typed over. */
    private void focusDateName() {
        javafx.application.Platform.runLater(() -> {
            if (box.lookup("#dates-field") instanceof TextField name) {
                name.requestFocus();
                name.selectAll();
            }
        });
    }

    /** The notices of a date, each with its ×, and the button that adds one. */
    private Node alarms(DateProperty date) {
        VBox rows = new VBox(4);
        for (int minutes : date.alarms()) {
            Label text = new Label(AlarmText.describe(minutes, date.allDay()), Icons.icon("clock", 14));
            text.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(6, text, removeButton(() -> apply(() -> editor.updateDate(card, date.withAlarms(
                    date.alarms().stream().filter(m -> m != minutes).toList())))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            rows.getChildren().add(row);
        }
        Button add = addButton("Adicionar aviso");
        add.setOnAction(e -> {
            javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
            for (int minutes : DateProperty.alarmChoices(date.allDay())) {
                if (!date.alarms().contains(minutes)) {
                    javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(AlarmText.describe(minutes, date.allDay()));
                    item.setOnAction(a -> {
                        List<Integer> all = new ArrayList<>(date.alarms());
                        all.add(minutes);
                        apply(() -> editor.updateDate(card, date.withAlarms(all)));
                    });
                    menu.getItems().add(item);
                }
            }
            menu.show(add, javafx.geometry.Side.BOTTOM, 0, 2);
        });
        rows.getChildren().add(add);
        return rows;
    }

    private Node dateFields(DateProperty date) {
        TextField name = new TextField(date.name());
        name.setId("dates-field");
        name.setPromptText("Nome (prova, entrega...)");
        commitOnEnterOrLeave(name, text -> {
            if (!text.strip().equals(date.name())) {
                apply(() -> editor.updateDate(card, date.withName(text.strip())));
            }
        });
        DatePicker day = new DatePicker(date.day());
        day.setId("date-day");
        day.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(day, Priority.ALWAYS);
        day.setOnAction(e -> {
            if (day.getValue() != null && !day.getValue().equals(date.day())) {
                apply(() -> editor.updateDate(card, date.movedTo(day.getValue())));
            }
        });
        TextField time = new TextField(date.time() == null ? "" : date.time().toString());
        time.setPromptText("hh:mm");
        time.setPrefWidth(64);
        time.setMinWidth(64);
        commitOnEnterOrLeave(time, text -> {
            java.time.LocalTime parsed = parseTime(text);
            if (text.isBlank() ? date.time() != null : parsed != null && !parsed.equals(date.time())) {
                apply(() -> editor.updateDate(card, date.withTime(text.isBlank() ? null : parsed)));
            }
        });
        HBox when = new HBox(6, day, time);
        when.setAlignment(Pos.CENTER_LEFT);
        VBox fields = new VBox(6, name, when);
        fields.getChildren().addAll(repetition(date));
        fields.getChildren().add(alarms(date));
        fields.getStyleClass().add("date-fields");
        return fields;
    }

    /**
     * The repetition of a date (item 21): how often and every how many, the days of a weekly
     * one, and when it ends, never, after a number of times or on a day. A rule written by hand
     * that the editor cannot show is kept as it is, with "Não repete" to take it away.
     */
    private List<Node> repetition(DateProperty date) {
        io.github.luanfrombrazil.secondbrain.property.RecurrenceRule rule =
                io.github.luanfrombrazil.secondbrain.property.RecurrenceRule.parse(date.recurrence());
        Consumer<io.github.luanfrombrazil.secondbrain.property.RecurrenceRule> save = next -> apply(() ->
                editor.updateDate(card, date.withRecurrence(next == null ? null : next.toRule())));
        List<Choice> frequencies = new ArrayList<>(REPEATS);
        String current = rule == null ? date.recurrence() : "FREQ=" + rule.frequency();
        if (rule == null && date.recurrence() != null) {
            frequencies.add(new Choice(date.recurrence(), date.recurrence()));
        }
        ComboBox<Choice> frequency = combo(frequencies, current, chosen -> {
            if (chosen == null) {
                save.accept(null);
            } else if (io.github.luanfrombrazil.secondbrain.property.RecurrenceRule.FREQUENCIES.contains(chosen.replace("FREQ=", ""))) {
                String next = chosen.substring("FREQ=".length());
                var changed = rule == null
                        ? io.github.luanfrombrazil.secondbrain.property.RecurrenceRule.every(next)
                        : rule.withFrequency(next);
                // Toda semana starts on the weekday of the date, marked and written in BYDAY.
                if ("WEEKLY".equals(next) && changed.days().isEmpty()) {
                    changed = changed.withDays(java.util.EnumSet.of(date.day().getDayOfWeek()));
                }
                save.accept(changed);
            }
        });
        frequency.setMaxWidth(Double.MAX_VALUE);
        List<Node> rows = new ArrayList<>(List.of(frequency));
        if (rule == null) {
            return rows;
        }
        javafx.scene.control.Spinner<Integer> interval = new javafx.scene.control.Spinner<>(1, 99, rule.interval());
        interval.setEditable(true);
        interval.setPrefWidth(80);
        interval.setMinWidth(80);
        interval.valueProperty().addListener((o, was, now) -> {
            if (now != null && now != rule.interval()) {
                save.accept(rule.withInterval(now));
            }
        });
        Label unit = new Label(switch (rule.frequency()) {
            case "DAILY" -> rule.interval() == 1 ? "dia" : "dias";
            case "WEEKLY" -> rule.interval() == 1 ? "semana" : "semanas";
            case "MONTHLY" -> rule.interval() == 1 ? "mês" : "meses";
            default -> rule.interval() == 1 ? "ano" : "anos";
        });
        Label every = new Label("A cada");
        every.getStyleClass().add("row-detail");
        HBox intervalRow = new HBox(6, every, interval, unit);
        intervalRow.setAlignment(Pos.CENTER_LEFT);
        rows.add(intervalRow);
        if ("WEEKLY".equals(rule.frequency())) {
            HBox days = new HBox(3);
            String[] initials = {"S", "T", "Q", "Q", "S", "S", "D"};
            java.util.Set<java.time.DayOfWeek> chosen = rule.days().isEmpty()
                    ? java.util.EnumSet.of(date.day().getDayOfWeek()) : rule.days();
            for (java.time.DayOfWeek weekday : java.time.DayOfWeek.values()) {
                javafx.scene.control.ToggleButton toggle = new javafx.scene.control.ToggleButton(initials[weekday.getValue() - 1]);
                toggle.getStyleClass().add("weekday-toggle");
                toggle.setId("weekday-" + weekday.getValue());
                toggle.setSelected(chosen.contains(weekday));
                toggle.setTooltip(new Tooltip(weekday.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.of("pt", "BR"))));
                toggle.setOnAction(e -> {
                    java.util.Set<java.time.DayOfWeek> next = java.util.EnumSet.noneOf(java.time.DayOfWeek.class);
                    next.addAll(chosen);
                    if (toggle.isSelected()) {
                        next.add(weekday);
                    } else {
                        next.remove(weekday);
                    }
                    if (next.isEmpty()) {
                        // The last day left stays on: a weekly repetition needs one.
                        toggle.setSelected(true);
                        return;
                    }
                    save.accept(rule.withDays(next));
                });
                days.getChildren().add(toggle);
            }
            rows.add(days);
        }
        List<Choice> endings = List.of(new Choice("never", "Termina: nunca"), new Choice("count", "Termina depois de"),
                new Choice("until", "Termina em"));
        String ending = rule.count() != null ? "count" : rule.until() != null ? "until" : "never";
        ComboBox<Choice> end = combo(endings, ending, chosenEnd -> {
            if ("count".equals(chosenEnd)) {
                save.accept(rule.endingAfter(10));
            } else if ("until".equals(chosenEnd)) {
                save.accept(rule.endingOn(date.day().plusMonths(3)));
            } else {
                save.accept(rule.endless());
            }
        });
        // The ending takes its own line, and the count or the day the next one, so nothing is cut.
        end.setMaxWidth(Double.MAX_VALUE);
        rows.add(end);
        HBox endRow = new HBox(6);
        endRow.setAlignment(Pos.CENTER_LEFT);
        if (rule.count() != null) {
            javafx.scene.control.Spinner<Integer> times = new javafx.scene.control.Spinner<>(1, 999, rule.count());
            times.setEditable(true);
            times.setId("repeat-count");
            times.setPrefWidth(90);
            times.setMinWidth(90);
            times.valueProperty().addListener((o, was, now) -> {
                if (now != null && !now.equals(rule.count())) {
                    save.accept(rule.endingAfter(now));
                }
            });
            endRow.getChildren().addAll(times, new Label(rule.count() == 1 ? "vez" : "vezes"));
        } else if (rule.until() != null) {
            DatePicker until = new DatePicker(rule.until());
            until.setId("repeat-until");
            until.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(until, Priority.ALWAYS);
            until.setOnAction(e -> {
                if (until.getValue() != null && !until.getValue().equals(rule.until())) {
                    save.accept(rule.endingOn(until.getValue()));
                }
            });
            endRow.getChildren().add(until);
        }
        if (!endRow.getChildren().isEmpty()) {
            rows.add(endRow);
        }
        return rows;
    }

    private static String repeatName(String rule) {
        io.github.luanfrombrazil.secondbrain.property.RecurrenceRule parsed =
                io.github.luanfrombrazil.secondbrain.property.RecurrenceRule.parse(rule);
        return parsed == null ? rule : parsed.describe();
    }

    /** "14:00", "14h", "9:30" or "9"; null when it is not a time. */
    static java.time.LocalTime parseTime(String text) {
        String clean = text.strip().toLowerCase(java.util.Locale.ROOT).replace('h', ':');
        if (clean.endsWith(":")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        try {
            String[] parts = clean.split(":");
            int hour = Integer.parseInt(parts[0]);
            int minute = parts.length > 1 && !parts[1].isEmpty() ? Integer.parseInt(parts[1]) : 0;
            return java.time.LocalTime.of(hour, minute);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Node tasksSection() {
        List<TasksProperty.Task> tasks = card.property(TasksProperty.class).map(TasksProperty::tasks).orElse(List.of());
        long done = tasks.stream().filter(TasksProperty.Task::done).count();
        VBox section = section("Tarefas", tasks.isEmpty() ? "" : done + "/" + tasks.size());
        if (!tasks.isEmpty()) {
            // The bar of the header, as in the screens.
            HBox head = (HBox) section.getChildren().getFirst();
            head.getChildren().add(progressBar((double) done / tasks.size()));
        }
        for (int i = 0; i < tasks.size(); i++) {
            int index = i;
            CheckBox task = new CheckBox(tasks.get(i).text());
            task.setSelected(tasks.get(i).done());
            if (tasks.get(i).done()) {
                task.getStyleClass().add("task-done");
            }
            task.setOnAction(e -> apply(() -> editor.setTaskDone(card, index, task.isSelected())));
            task.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(task, Priority.ALWAYS);
            HBox row = new HBox(8, Icons.icon("handle", 14, Color.web("#7a7e86")), task,
                    removeButton(() -> apply(() -> editor.removeTask(card, index))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            section.getChildren().add(row);
        }
        section.getChildren().add(withId("tasks-field", addField("Adicionar tarefa", text -> apply(() -> editor.addTask(card, text)))));
        return section;
    }

    /**
     * The texts of the card, each a name and a value, then an empty line to write a new one: the
     * card gains the text when its value is written, and loses it when the value is erased.
     */
    private Node propertiesSection(Track track) {
        // The text is one plain field at the end of the editor: the card has it once something is
        // written, and loses it when the field is emptied. Texts with a name, made before, show above it.
        List<TextProperty> texts = card.properties().stream()
                .filter(TextProperty.class::isInstance).map(TextProperty.class::cast).toList();
        TextProperty plain = texts.stream().filter(t -> TEXT.equals(t.name())).findFirst().orElse(null);
        VBox section = section("Texto", "");
        for (TextProperty text : texts) {
            if (text == plain) {
                continue;
            }
            Label name = new Label(text.name());
            name.getStyleClass().add("row-detail");
            TextField value = new TextField(text.value());
            value.getStyleClass().add("inline-field");
            commitOnEnterOrLeave(value, entered -> {
                if (entered.isBlank()) {
                    apply(() -> editor.removeProperty(card, text));
                } else if (!entered.equals(text.value())) {
                    apply(() -> editor.setTextValue(card, text, entered));
                }
            });
            VBox column = new VBox(1, name, value);
            HBox.setHgrow(column, Priority.ALWAYS);
            HBox row = new HBox(10, column, removeButton(() -> apply(() -> editor.removeProperty(card, text))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            section.getChildren().add(row);
        }
        TextArea field = new TextArea(plain == null ? "" : plain.value());
        field.setWrapText(true);
        field.setPrefRowCount(4);
        field.getStyleClass().add("card-text-field");
        commitOnLeave(field, () -> {
            String written = field.getText() == null ? "" : field.getText().strip();
            if (plain == null && !written.isEmpty()) {
                apply(() -> editor.addText(card, TEXT, written));
            } else if (plain != null && written.isEmpty()) {
                apply(() -> editor.removeProperty(card, plain));
            } else if (plain != null && !written.equals(plain.value())) {
                apply(() -> editor.setTextValue(card, plain, written));
            }
        });
        section.getChildren().add(field);
        return section;
    }

    /**
     * The videos: each with its thumbnail, title, channel and date, a click opening it in the
     * browser; a YouTube link pasted in the field adds one, and the card gains Vídeos with it.
     */
    private Node videosSection() {
        List<io.github.luanfrombrazil.secondbrain.property.VideosProperty.Video> videos = card
                .property(io.github.luanfrombrazil.secondbrain.property.VideosProperty.class)
                .map(io.github.luanfrombrazil.secondbrain.property.VideosProperty::videos).orElse(List.of());
        VBox section = section("Vídeos", videos.isEmpty() ? "" : String.valueOf(videos.size()));
        for (int i = 0; i < videos.size(); i++) {
            int index = i;
            var video = videos.get(i);
            Node picture = thumbnail(video);
            Label title = new Label(video.known() ? video.title() : video.url());
            title.getStyleClass().add("video-title");
            title.setWrapText(true);
            title.setMaxHeight(36);
            List<String> about = new ArrayList<>();
            if (video.channel() != null) {
                about.add(video.channel());
            }
            if (video.published() != null) {
                try {
                    about.add(java.time.LocalDate.parse(video.published()).format(DAY));
                } catch (java.time.format.DateTimeParseException ignored) {
                    about.add(video.published());
                }
            }
            Label detail = new Label(String.join(" · ", about));
            detail.getStyleClass().add("row-detail");
            detail.setWrapText(true);
            detail.setWrapText(true);
            VBox text = new VBox(2, title, detail);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(10, picture, text, removeButton(() -> apply(() -> editor.removeVideo(card, index))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().addAll("editor-row", "video-row");
            row.setOnMouseClicked(e -> {
                if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                    host.openLink(video.url());
                }
            });
            Tooltip.install(row, new Tooltip(video.url()));
            section.getChildren().add(row);
        }
        section.getChildren().add(withId("videos-field", addField("Colar link do YouTube", text -> {
            if (io.github.luanfrombrazil.secondbrain.video.YouTube.isVideo(text)) {
                apply(() -> editor.addVideo(card, text));
                host.fetchVideos(card);
            }
        })));
        return section;
    }

    /**
     * The repository of the card on GitHub (D-109): its owner and name, a click opening it in the
     * browser; a link of GitHub pasted in the field becomes it, and the card may then be a Projeto.
     */
    private Node repositorySection() {
        var repository = card.property(io.github.luanfrombrazil.secondbrain.property.RepositoryProperty.class)
                .map(io.github.luanfrombrazil.secondbrain.property.RepositoryProperty::repository).orElse(null);
        VBox section = section("Repositório", "");
        if (repository != null) {
            String[] named = io.github.luanfrombrazil.secondbrain.project.GitHub.repository(repository.url())
                    .orElse(new String[]{repository.owner(), repository.name()});
            Label title = new Label(repository.name() != null ? repository.name() : named[1]);
            title.getStyleClass().add("video-title");
            Label detail = new Label(repository.owner() != null ? repository.owner() : named[0] == null ? "" : named[0]);
            detail.getStyleClass().add("row-detail");
            VBox text = new VBox(2, title, detail);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(10, io.github.luanfrombrazil.secondbrain.ui.Icons.icon("git-branch", 16), text,
                    removeButton(() -> apply(() -> editor.removeRepository(card))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            row.setOnMouseClicked(e -> {
                if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                    host.openLink(repository.url());
                }
            });
            Tooltip.install(row, new Tooltip(repository.url()));
            section.getChildren().add(row);
        } else {
            section.getChildren().add(withId("repository-field", addField("Colar link do GitHub", text -> {
                if (io.github.luanfrombrazil.secondbrain.project.GitHub.isRepository(text)) {
                    apply(() -> editor.setRepository(card, text));
                    host.fetchRepository(card);
                }
            })));
        }
        return section;
    }

    /**
     * The bibliography: works of the Biblioteca, each opening in the reader, the ★ marking the main
     * ones. A work whose file went away stays as a ghost. The field searches the Biblioteca.
     */
    private Node bibliographySection() {
        List<io.github.luanfrombrazil.secondbrain.property.BibliographyProperty.Work> works = card
                .property(io.github.luanfrombrazil.secondbrain.property.BibliographyProperty.class)
                .map(io.github.luanfrombrazil.secondbrain.property.BibliographyProperty::works).orElse(List.of());
        VBox section = section("Bibliografia", works.isEmpty() ? "" : String.valueOf(works.size()));
        for (int i = 0; i < works.size(); i++) {
            int index = i;
            var work = works.get(i);
            boolean found = host.workFound(work.key());
            Label title = new Label(work.title());
            title.getStyleClass().add("video-title");
            title.setWrapText(true);
            Label detail = new Label(work.author() == null ? "" : work.author());
            detail.getStyleClass().add("row-detail");
            detail.setWrapText(true);
            detail.setWrapText(true);
            VBox text = new VBox(2, title);
            if (work.author() != null) {
                text.getChildren().add(detail);
            }
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button star = new Button();
            star.setGraphic(Icons.icon("star", 14, work.main() ? Color.web("#f2c94c") : Color.web("#5c6068")));
            star.getStyleClass().addAll("icon-button", "work-star");
            star.setTooltip(new Tooltip(work.main() ? "Principal" : "Complementar"));
            star.setAccessibleText(work.main() ? "Principal" : "Complementar");
            star.setOnAction(e -> {
                apply(() -> editor.setWorkMain(card, index, !work.main()));
                e.consume();
            });
            HBox row = new HBox(10, Icons.icon("book", 16), text, star,
                    removeButton(() -> apply(() -> editor.removeWork(card, index))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().addAll("editor-row", "work-row");
            if (found) {
                row.setOnMouseClicked(e -> {
                    if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                        host.openWork(work.key());
                    }
                });
            } else {
                row.getStyleClass().add("work-ghost");
            }
            section.getChildren().add(row);
        }
        section.getChildren().add(workField());
        return section;
    }

    /** The field that searches the Biblioteca by title or author; a pick joins the bibliography. */
    private Node workField() {
        Node box = addField("Adicionar da Biblioteca", text -> {
        });
        TextField field = (TextField) ((StackPane) box).getChildren().getFirst();
        field.setId("bibliography-field");
        ContextMenu matches = new ContextMenu();
        matches.getStyleClass().add("work-matches");
        Runnable show = () -> {
            var bibliography = card.property(io.github.luanfrombrazil.secondbrain.property.BibliographyProperty.class);
            String typed = field.getText().strip().toLowerCase(java.util.Locale.ROOT);
            matches.getItems().clear();
            for (var work : host.libraryWorks()) {
                if (bibliography.map(b -> b.has(work.key())).orElse(false)) {
                    continue;
                }
                String about = (work.title() + " " + Objects.requireNonNullElse(work.author(), ""))
                        .toLowerCase(java.util.Locale.ROOT);
                if (!typed.isEmpty() && !about.contains(typed)) {
                    continue;
                }
                Label name = new Label(work.title());
                VBox lines = new VBox(1, name);
                if (work.author() != null) {
                    Label author = new Label(work.author());
                    author.getStyleClass().add("label-text");
                    lines.getChildren().add(author);
                }
                CustomMenuItem item = new CustomMenuItem(lines, true);
                item.setOnAction(e -> apply(() -> editor.addWork(card, work)));
                matches.getItems().add(item);
                if (matches.getItems().size() == 8) {
                    break;
                }
            }
            MenuItem search = new MenuItem("Buscar livro", Icons.icon("search", 14));
            search.setOnAction(e -> host.searchLibrary(card, field.getText().strip()));
            matches.getItems().add(search);
            if (!matches.isShowing() && field.getScene() != null) {
                matches.show(field, javafx.geometry.Side.BOTTOM, 0, 2);
            }
        };
        field.textProperty().addListener((o, was, now) -> show.run());
        field.focusedProperty().addListener((o, was, focused) -> {
            if (focused) {
                show.run();
            }
        });
        field.setOnAction(e -> {
            if (!matches.getItems().isEmpty()) {
                matches.getItems().getFirst().fire();
            }
        });
        return box;
    }

    /** The 16:9 thumbnail from the cache, or a dark frame with the play mark until it comes. */
    private Node thumbnail(io.github.luanfrombrazil.secondbrain.property.VideosProperty.Video video) {
        java.nio.file.Path file = video.thumbnail() == null ? null : host.videoThumbnail(video.thumbnail());
        StackPane frame = new StackPane();
        frame.getStyleClass().add("video-thumb");
        frame.setMinSize(64, 36);
        frame.setPrefSize(64, 36);
        frame.setMaxSize(64, 36);
        if (file != null && java.nio.file.Files.exists(file)) {
            javafx.scene.image.ImageView image = new javafx.scene.image.ImageView(
                    new javafx.scene.image.Image(file.toUri().toString(), 128, 72, true, true, true));
            image.setFitWidth(64);
            image.setFitHeight(36);
            image.setPreserveRatio(false);
            javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(64, 36);
            clip.setArcWidth(8);
            clip.setArcHeight(8);
            image.setClip(clip);
            frame.getChildren().add(image);
        } else {
            frame.getChildren().add(Icons.icon("play", 14, Color.web("#c8cad0")));
        }
        return frame;
    }

    /** The name of the card's plain text, the one field at the end of the editor. */
    static final String TEXT = "Texto";


    private Node footer() {
        // Only the red bin; its name shows under the mouse.
        Button delete = new Button();
        delete.setGraphic(Icons.icon("trash", 16, Color.web("#e5484d")));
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
    private static VBox section(String title, String count) {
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

    private static Node progressBar(double value) {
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

    private ComboBox<Choice> combo(List<Choice> choices, String currentId, Consumer<String> onChange) {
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
    private static Button removeButton(Runnable remove) {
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

    private static Button addButton(String text) {
        Button button = new Button(text, Icons.icon("plus", 14));
        button.getStyleClass().add("add-button");
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    /** "+ Adicionar..." that turns into a field: Enter adds, Esc gives up. */
    /** The field inside an add box, named so Adicionar › can put the keyboard in it. */
    private static Node withId(String id, Node box) {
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
            pickNewDate();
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

    private Node addField(String prompt, Consumer<String> onSubmit) {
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

    private void commitOnEnterOrLeave(TextField field, Consumer<String> onCommit) {
        field.setOnAction(e -> onCommit.accept(field.getText()));
        commitOnLeave(field, () -> onCommit.accept(field.getText()));
    }

    /** The commit of the field being typed in, run by {@link #saveNow()} when the panel goes to another card. */
    private Runnable pendingCommit;

    /** Commits when the field loses the focus, or earlier by {@link #saveNow()}, but only once. */
    private void commitOnLeave(javafx.scene.control.TextInputControl field, Runnable commit) {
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

    private void apply(Change change) {
        try {
            change.run();
            host.edited();
        } catch (IOException e) {
            host.showError(e);
        }
    }

    private static String web(Color color) {
        return String.format("#%02x%02x%02x", Math.round(color.getRed() * 255),
                Math.round(color.getGreen() * 255), Math.round(color.getBlue() * 255));
    }
}

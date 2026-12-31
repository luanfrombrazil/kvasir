package io.github.luanfrombrazil.kvasir.calendar;

import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The calendar, in month or week (5.7). Each date of a card shows on its days as "name · card",
 * in the color of the card's track, and the dates of every track show together. At the side,
 * one box per track shows or hides its dates, and the cards without a date wait to be dragged
 * to a day.
 */
public final class CalendarView extends BorderPane {

    public enum Mode { MONTH, WEEK, DAY }

    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final int ENTRIES_PER_DAY = 4;
    private static final double HOUR_HEIGHT = 44;
    private static final double HOUR_LABEL_WIDTH = 52;
    private static final String DATE_DRAG = "kvasir-date:";
    private static final String CARD_DRAG = "kvasir-card:";

    private final Label period = new Label();
    private final ToggleButton month = new ToggleButton("Mês");
    private final ToggleButton week = new ToggleButton("Semana");
    private final ToggleButton dayButton = new ToggleButton("Dia");
    private final VBox side = new VBox(6);
    private CalendarSource source;
    private LocalDate shown = CalendarSettings.today();

    private Mode mode = Mode.MONTH;
    /** The line of the time now on today's hours, moved every half minute. */
    private final List<NowLine> nowLines = new java.util.ArrayList<>();
    private LocalDate nowDay = CalendarSettings.today();
    private final javafx.animation.Timeline clock = new javafx.animation.Timeline(
            new javafx.animation.KeyFrame(javafx.util.Duration.seconds(30), e -> moveNow()));
    private Runnable onModeChange = () -> { };
    /** Tells why a date was not put where it was dropped, as Recusar of Configurações asks. */
    private java.util.function.Consumer<String> onRefused = text -> { };

    public void setOnRefused(java.util.function.Consumer<String> action) {
        onRefused = action;
    }

    private static CalendarSettings settings() {
        return CalendarSettings.current();
    }

    public CalendarView() {
        getStyleClass().add("calendar");
        setTop(header());
        side.setPadding(new Insets(12));
        side.setPrefWidth(228);
        side.setMaxHeight(Region.USE_PREF_SIZE);
        side.getStyleClass().add("calendar-side");
        BorderPane.setMargin(side, new Insets(56, 24, 24, 0));
        BorderPane.setAlignment(side, Pos.TOP_RIGHT);
        setRight(side);
        clock.setCycleCount(javafx.animation.Animation.INDEFINITE);
        clock.play();
    }

    /** Moves the line of the time now; past midnight, the view shows the new day as today. */
    private void moveNow() {
        if (!CalendarSettings.today().equals(nowDay)) {
            nowDay = CalendarSettings.today();
            if (source != null) {
                refresh();
            }
            return;
        }
        nowLines.forEach(Region::requestLayout);
    }

    public void setSource(CalendarSource source) {
        this.source = source;
    }

    public Mode mode() {
        return mode;
    }

    /** Called when the user switches between month and week, so the choice can be saved. */
    public void setOnModeChange(Runnable action) {
        onModeChange = action;
    }

    public void setMode(Mode next) {
        mode = next;
        (next == Mode.MONTH ? month : next == Mode.WEEK ? week : dayButton).setSelected(true);
        refresh();
    }

    public void showDay(LocalDate day) {
        shown = day;
        refresh();
    }

    /** Draws everything again from the source. */
    public void refresh() {
        if (source == null) {
            return;
        }
        side();
        if (mode == Mode.MONTH) {
            YearMonth yearMonth = YearMonth.from(shown);
            String name = capitalized(yearMonth.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, PT_BR));
            period.setText(name + " de " + yearMonth.getYear());
            setCenter(withMargin(monthGrid(yearMonth)));
        } else if (mode == Mode.WEEK) {
            LocalDate first = weekStart(shown);
            period.setText(weekTitle(first) + weekNumber(first));
            List<LocalDate> days = java.util.stream.IntStream.range(0, 7).mapToObj(first::plusDays)
                    .filter(settings()::shows).toList();
            setCenter(withMargin(weekGrid(days)));
        } else {
            period.setText(capitalized(shown.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", PT_BR)))
                    + weekNumber(shown));
            setCenter(withMargin(weekGrid(List.of(shown))));
        }
    }

    /** " · semana 49", when Configurações asks for the numbers of the weeks. */
    private static String weekNumber(LocalDate day) {
        return settings().weekNumbers() ? " · semana " + week(day) : "";
    }

    /** The number of the week of that day, counted from the first day of the week chosen. */
    static int week(LocalDate day) {
        DayOfWeek first = settings().firstDay();
        return day.get(java.time.temporal.WeekFields.of(first, first == DayOfWeek.MONDAY ? 4 : 1).weekOfWeekBasedYear());
    }

    /** "6 dez. – 12 dez. de 2026"; a week that goes into the next year shows both years. */
    static String weekTitle(LocalDate first) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("d MMM", PT_BR);
        LocalDate last = first.plusDays(6);
        if (first.getYear() == last.getYear()) {
            return first.format(format) + " – " + last.format(format) + " de " + first.getYear();
        }
        return first.format(format) + " de " + first.getYear() + " – " + last.format(format) + " de " + last.getYear();
    }

    private Node header() {
        Button previous = new Button();
        previous.setGraphic(Icons.icon("chevron-left", 16));
        previous.getStyleClass().add("icon-button");
        previous.setOnAction(e -> step(-1));
        Button next = new Button();
        next.setGraphic(Icons.icon("chevron-right", 16));
        next.getStyleClass().add("icon-button");
        next.setOnAction(e -> step(1));
        Button today = new Button("Hoje");
        today.setOnAction(e -> {
            if (shown.equals(CalendarSettings.today())) {
                source.openToday();
            } else {
                showDay(CalendarSettings.today());
            }
        });

        period.getStyleClass().add("calendar-period");
        ToggleGroup group = new ToggleGroup();
        month.setToggleGroup(group);
        week.setToggleGroup(group);
        dayButton.setToggleGroup(group);
        month.setSelected(true);
        group.selectedToggleProperty().addListener((o, before, now) -> {
            if (now == null) {
                before.setSelected(true);
            } else {
                Mode chosen = now == month ? Mode.MONTH : now == week ? Mode.WEEK : Mode.DAY;
                if (chosen != mode) {
                    mode = chosen;
                    refresh();
                    onModeChange.run();
                }
            }
        });
        HBox modes = new HBox(2, month, week, dayButton);
        modes.getStyleClass().add("view-tabs");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(6, period, previous, next, today, space, modes);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(18, 24, 12, 24));
        header.getStyleClass().add("calendar-header");
        return header;
    }

    private static Node withMargin(Node grid) {
        BorderPane.setMargin(grid, new Insets(0, 20, 24, 24));
        return grid;
    }

    private void step(int direction) {
        shown = switch (mode) {
            case MONTH -> shown.plusMonths(direction);
            case WEEK -> shown.plusWeeks(direction);
            case DAY -> {
                LocalDate next = shown.plusDays(direction);
                while (!settings().shows(next)) {
                    next = next.plusDays(direction);
                }
                yield next;
            }
        };
        refresh();
    }

    /** At the right, as in the screens: the cards without a date, then one box per track. */
    private void side() {
        side.getChildren().clear();
        List<CalendarSource.Undated> cards = source.undated();
        Label undated = new Label("Sem data");
        undated.getStyleClass().add("kanban-column-name");
        Label count = new Label(String.valueOf(cards.size()));
        count.getStyleClass().add("side-count");
        HBox title = new HBox(8, undated, count);
        title.setAlignment(Pos.CENTER_LEFT);
        side.getChildren().add(title);
        for (CalendarSource.Undated card : cards) {
            // The state as a tab, as on the kanban (Figma, Visualizações).
            Region stripe = new Region();
            stripe.getStyleClass().add("kanban-tab");
            stripe.setMinHeight(6);
            stripe.setPrefHeight(6);
            stripe.setMaxWidth(66);
            stripe.setStyle("-fx-background-color: " + Palette.hex(card.color()) + ";");
            Label name = new Label(card.title());
            name.getStyleClass().add("kanban-card-title");
            name.setWrapText(true);
            VBox body = new VBox(6, name);
            if (!card.typeName().isEmpty()) {
                Label type = new Label(card.typeName(), Icons.icon("course", 13));
                type.getStyleClass().add("card-meta");
                type.setGraphicTextGap(6);
                body.getChildren().add(type);
            }
            body.setPadding(new Insets(9, 12, 10, 12));
            body.getStyleClass().add("kanban-card");
            VBox label = new VBox(stripe, body);
            VBox.setMargin(stripe, new Insets(0, 0, 0, 8));
            label.setMaxWidth(Double.MAX_VALUE);
            label.setOnDragDetected(e -> {
                Dragboard board = label.startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.putString(CARD_DRAG + card.id());
                board.setContent(content);
                e.consume();
            });
            label.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                    source.openCard(card.id());
                }
            });
            side.getChildren().add(label);
        }
        Label calendars = new Label("Calendários");
        calendars.getStyleClass().add("kanban-column-name");
        calendars.setPadding(new Insets(10, 0, 0, 0));
        side.getChildren().add(calendars);
        for (CalendarSource.TrackCalendar track : source.tracks()) {
            CheckBox box = new CheckBox(track.name());
            box.setSelected(track.visible());
            box.setGraphic(new Circle(5, track.color()));
            box.setOnAction(e -> source.trackShown(track.id(), box.isSelected()));
            side.getChildren().add(box);
        }
    }

    /** Weeks start on the day of Configurações, Sunday unless it says Monday. */
    private static LocalDate weekStart(LocalDate day) {
        return settings().weekStart(day);
    }

    private static String shortName(DayOfWeek day) {
        return day.getDisplayName(TextStyle.SHORT, PT_BR).replace(".", "");
    }

    private static String capitalized(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private Map<LocalDate, List<CalendarEntry>> byDay(LocalDate from, LocalDate to) {
        boolean done = settings().showDone();
        return source.entries(from, to).stream().filter(e -> done || !e.done())
                .sorted(Comparator.comparing((CalendarEntry e) -> e.time() == null ? LocalTime.MIN : e.time())
                        .thenComparing(CalendarEntry::label))
                .collect(Collectors.groupingBy(CalendarEntry::day));
    }

    private Node monthGrid(YearMonth yearMonth) {
        LocalDate first = weekStart(yearMonth.atDay(1));
        LocalDate last = first.plusDays(41);
        Map<LocalDate, List<CalendarEntry>> entries = byDay(first, last);
        GridPane grid = new GridPane();
        grid.getStyleClass().add("calendar-grid");
        // The days of the week drawn, from the first one of Configurações, without the weekend when it is hidden.
        List<Integer> offsets = java.util.stream.IntStream.range(0, 7).filter(i -> settings().shows(first.plusDays(i)))
                .boxed().toList();
        for (int column = 0; column < offsets.size(); column++) {
            ColumnConstraints constraints = new ColumnConstraints();
            constraints.setPercentWidth(100.0 / offsets.size());
            constraints.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(constraints);
            Label name = new Label(shortName(first.plusDays(offsets.get(column)).getDayOfWeek()));
            name.getStyleClass().add("calendar-weekday");
            name.setMaxWidth(Double.MAX_VALUE);
            grid.add(name, column, 0);
        }
        grid.getRowConstraints().add(new RowConstraints());
        for (int row = 0; row < 6; row++) {
            RowConstraints constraints = new RowConstraints();
            constraints.setVgrow(Priority.ALWAYS);
            constraints.setPercentHeight(-1);
            grid.getRowConstraints().add(constraints);
            for (int column = 0; column < offsets.size(); column++) {
                LocalDate day = first.plusDays(row * 7L + offsets.get(column));
                Node cell = dayCell(day, YearMonth.from(day).equals(yearMonth), entries.getOrDefault(day, List.of()),
                        column == 0 && settings().weekNumbers() ? week(day) : -1);
                grid.add(cell, column, row + 1);
            }
        }
        return grid;
    }

    private Node dayCell(LocalDate day, boolean inMonth, List<CalendarEntry> entries, int weekNumber) {
        Label number = new Label(String.valueOf(day.getDayOfMonth()));
        number.getStyleClass().add("calendar-day-number");
        if (day.equals(CalendarSettings.today())) {
            number.getStyleClass().add("today");
        }
        Node top = number;
        if (weekNumber > 0) {
            Label week = new Label("S" + weekNumber);
            week.getStyleClass().add("calendar-week-number");
            Pane gap = new Pane();
            HBox.setHgrow(gap, Priority.ALWAYS);
            HBox line = new HBox(number, gap, week);
            line.setAlignment(Pos.CENTER_LEFT);
            top = line;
        }
        VBox cell = new VBox(3, top);
        cell.setPadding(new Insets(4));
        cell.getStyleClass().add("calendar-day");
        if (!inMonth) {
            cell.getStyleClass().add("outside");
        }
        cell.setMinHeight(90);
        entries.stream().limit(ENTRIES_PER_DAY).forEach(entry -> cell.getChildren().add(entry(entry, true)));
        if (entries.size() > ENTRIES_PER_DAY) {
            Label more = new Label("+" + (entries.size() - ENTRIES_PER_DAY));
            more.getStyleClass().add("label-text");
            cell.getChildren().add(more);
        }
        acceptDrops(cell, day, null, false, true);
        return cell;
    }

    private Node entry(CalendarEntry entry, boolean withTime) {
        String time = withTime && entry.time() != null ? settings().time(entry.time()) + " " : "";
        Label label = new Label((entry.done() ? "✓ " : "") + time + entry.label());
        label.getStyleClass().add("calendar-entry");
        label.setMaxWidth(Double.MAX_VALUE);
        // A dark chip with the state's color on its left edge, as in the Figma.
        label.setStyle("-fx-border-color: " + Palette.hex(entry.color()) + ";");
        label.setOnDragDetected(e -> {
            Dragboard board = label.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.putString(DATE_DRAG + entry.cardId() + "|" + entry.dateUid() + "|" + entry.start() + "|" + entry.day());
            board.setContent(content);
            e.consume();
        });
        label.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                source.openCard(entry.cardId());
            }
            e.consume();
        });
        label.setOnContextMenuRequested(e -> {
            entryMenu(entry).show(label, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        return label;
    }

    /** Right click on a date (menus de contexto, 7.1): the card it belongs to, and the date itself. */
    javafx.scene.control.ContextMenu entryMenu(CalendarEntry entry) {
        String id = entry.cardId();
        if (!source.isCard(id)) {
            return Menus.menu(List.of(Menus.item("Remover lembrete", Shortcuts.DELETE,
                    () -> source.removeDate(id, entry.dateUid()))));
        }
        return Menus.menu(List.of(
                Menus.main("Abrir card", Shortcuts.OPEN_CARD, () -> source.openCard(id)),
                Menus.item("Abrir nota", Shortcuts.OPEN_NOTE, () -> source.openNote(id)),
                Menus.item("Mostrar no grafo", () -> source.showInGraph(id)),
                Menus.line(),
                Menus.item("Editar data…", () -> source.editDate(id, entry.dateUid())),
                Menus.item("Duplicar data", () -> {
                    // At the same hour it falls over the date itself: refused when Configurações says so.
                    if (entry.time() == null || !refuses(entry.day(), entry.time(),
                            entry.end() == null ? settings().endOf(entry.time()) : entry.end(), null)) {
                        source.duplicateDate(id, entry.dateUid());
                    }
                }),
                Menus.line(),
                Menus.item("Remover esta data", Shortcuts.DELETE, () -> source.removeDate(id, entry.dateUid()))));
    }

    /** Right click on an empty day or hour (7.2). */
    private javafx.scene.control.ContextMenu cellMenu(Node target, LocalDate day, LocalTime hour, double screenX, double screenY) {
        return Menus.menu(List.of(
                Menus.disabled(Menus.item("Novo card aqui", () -> showCreator(target, day, hour, null, screenX, screenY)),
                        !source.canCreateCard()),
                Menus.item("Novo lembrete aqui", () -> {
                    asReminder = true;
                    showCreator(target, day, hour, null, screenX, screenY);
                }),
                Menus.line(),
                Menus.item("Ir para hoje", () -> showDay(CalendarSettings.today()))));
    }

    private javafx.stage.Popup creator;

    /** The small window of a new card: its title, then Enter creates it with the date shown. */
    /** The next creator opens on Lembrete, as Novo lembrete aqui asks. */
    private boolean asReminder;
    /** The arrow by Dia todo folded the band of the week. */
    private boolean allDayHidden;

    private void showCreator(Node owner, LocalDate day, LocalTime hour, LocalTime end, double screenX, double screenY) {
        if (creator != null) {
            creator.hide();
        }
        Label when = new Label(day.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                + (hour == null ? " · dia todo" : " · " + settings().time(hour)
                + (end == null ? "" : " – " + settings().time(end))));
        when.getStyleClass().add("row-detail");
        ToggleButton card = new ToggleButton("Card");
        ToggleButton reminder = new ToggleButton("Lembrete");
        ToggleGroup kinds = new ToggleGroup();
        card.setToggleGroup(kinds);
        reminder.setToggleGroup(kinds);
        card.setSelected(true);
        if (asReminder || !source.canCreateCard()) {
            reminder.setSelected(true);
            asReminder = false;
        }
        card.setDisable(!source.canCreateCard());
        kinds.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true);
            }
        });
        javafx.scene.control.TextField title = new javafx.scene.control.TextField();
        title.setPromptText("Título");
        title.setPrefWidth(240);
        Label hint = new Label("Enter cria · Esc cancela");
        hint.getStyleClass().add("shortcut-hint");
        VBox box = new VBox(8, new HBox(6, card, reminder), when, title, hint);
        box.getStyleClass().add("creator-popup");
        box.getStylesheets().addAll(getScene().getStylesheets());
        javafx.stage.Popup popup = new javafx.stage.Popup();
        popup.setAutoHide(true);
        popup.getContent().add(box);
        title.setOnAction(e -> {
            String text = title.getText().strip();
            popup.hide();
            if (!text.isEmpty() && hour != null
                    && refuses(day, hour, end == null ? settings().endOf(hour) : end, null)) {
                return;
            }
            if (!text.isEmpty()) {
                if (reminder.isSelected()) {
                    source.createReminder(text, day, hour);
                } else if (end == null) {
                    source.createCard(text, day, hour);
                } else {
                    source.createCard(text, day, hour, end);
                }
            }
        });
        title.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                popup.hide();
            }
        });
        creator = popup;
        popup.show(owner, screenX, screenY);
        title.requestFocus();
    }

    /** For tests: the window of a new card, while it is open. */
    public javafx.stage.Popup creator() {
        return creator;
    }

    /**
     * A day of the month, an hour of the week, or the week's all-day band.
     *
     * @param hour     the hour the drop sets, or null to keep the time
     * @param clearTime the all-day band: a date dropped there loses its time
     * @param clickCreates a double click on it creates a card; the hours of the week handle their own clicks
     */
    private void acceptDrops(Region target, LocalDate day, LocalTime hour, boolean clearTime, boolean clickCreates) {
        // A double click on an empty day creates a card on that day; the hours of the week create with a click.
        target.setOnMouseClicked(e -> {
            if (clickCreates && e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                showCreator(target, day, hour, null, e.getScreenX(), e.getScreenY());
                e.consume();
            }
        });
        target.setOnContextMenuRequested(e -> {
            cellMenu(target, day, hour, e.getScreenX(), e.getScreenY()).show(target, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        target.setOnDragOver(e -> {
            if (dragged(e) != null) {
                e.acceptTransferModes(TransferMode.MOVE);
            }
            e.consume();
        });
        target.setOnDragEntered(e -> {
            if (dragged(e) != null) {
                target.getStyleClass().add("drop-target");
            }
        });
        target.setOnDragExited(e -> target.getStyleClass().remove("drop-target"));
        target.setOnDragDropped(e -> {
            String text = dragged(e);
            if (text == null) {
                e.setDropCompleted(false);
                return;
            }
            if (text.startsWith(CARD_DRAG)) {
                if (hour == null || !refuses(day, hour, settings().endOf(hour), null)) {
                    source.addDate(text.substring(CARD_DRAG.length()), day, hour);
                }
            } else {
                String[] parts = text.substring(DATE_DRAG.length()).split("\\|");
                LocalDate start = LocalDate.parse(parts[2]);
                LocalDate grabbedDay = LocalDate.parse(parts[3]);
                CalendarEntry grabbed = source.entries(grabbedDay, grabbedDay).stream()
                        .filter(entry -> entry.dateUid().equals(parts[1])).findFirst().orElse(null);
                LocalTime from = hour != null ? hour : clearTime || grabbed == null ? null : grabbed.time();
                if (from != null && refuses(day, from, grabbed == null || grabbed.time() == null || grabbed.end() == null
                        ? settings().endOf(from) : endAfter(from, grabbed), parts[1])) {
                    e.setDropCompleted(false);
                    e.consume();
                    return;
                }
                // A date over several days keeps the day under the mouse where it is dropped.
                LocalDate newStart = start.plusDays(java.time.temporal.ChronoUnit.DAYS.between(grabbedDay, day));
                if (!newStart.equals(start)) {
                    source.moveDate(parts[0], parts[1], start, newStart);
                }
                if (hour != null || clearTime) {
                    source.setDateTime(parts[0], parts[1], hour);
                }
            }
            e.setDropCompleted(true);
            e.consume();
        });
    }

    /** The end of a date moved to start at that time, as long as it was: on that day, midnight at the latest. */
    private static LocalTime endAfter(LocalTime start, CalendarEntry moved) {
        int length = Math.max(SNAP, (int) ChronoUnit.DAYS.between(moved.start(), moved.last()) * DAY_MINUTES
                + minutes(moved.end()) - minutes(moved.time()));
        int end = minutes(start) + length;
        return end >= DAY_MINUTES ? LocalTime.of(23, 59) : time(end);
    }

    /**
     * Whether a date from start to end on that day falls over another and Configurações says to
     * refuse it; then it says why. The date being moved, by its uid, does not count.
     */
    private boolean refuses(LocalDate day, LocalTime start, LocalTime end, String uid) {
        if (!CalendarSettings.REFUSE.equals(settings().overlap())) {
            return false;
        }
        int from = minutes(start);
        int to = Math.max(from + 1, minutes(end));
        boolean busy = source.entries(day, day).stream()
                .filter(entry -> entry.time() != null && !entry.dateUid().equals(uid))
                .anyMatch(entry -> {
                    int otherFrom = minutes(entry.startThatDay());
                    int otherTo = entry.endThatDay() == null ? minutes(settings().endOf(entry.startThatDay()))
                            : minutes(entry.endThatDay());
                    return from < Math.max(otherFrom + 1, otherTo) && otherFrom < to;
                });
        if (busy) {
            onRefused.accept("Esse horário já tem outra data.");
        }
        return busy;
    }

    private static String dragged(DragEvent e) {
        Dragboard board = e.getDragboard();
        if (!board.hasString()) {
            return null;
        }
        String text = board.getString();
        return text.startsWith(DATE_DRAG) || text.startsWith(CARD_DRAG) ? text : null;
    }

    /**
     * Seven equal columns of hours; the header puts each day exactly over its column, wherever
     * the scroll pane, its border and its scroll bar leave it.
     */
    private Node weekGrid(List<LocalDate> days) {
        nowLines.clear();
        nowDay = CalendarSettings.today();
        Map<LocalDate, List<CalendarEntry>> entries = byDay(days.getFirst(), days.getLast());
        // Dia todo above the line, the hours of the day below it; the arrow hides the band.
        long allDayCount = entries.values().stream().flatMap(List::stream).filter(e -> e.time() == null).count();
        Label band = new Label(allDayHidden ? (allDayCount > 0 ? "+" + allDayCount : "") : "Dia todo");
        band.getStyleClass().add("calendar-band");
        band.setWrapText(true);
        Button fold = new Button();
        fold.setGraphic(Icons.icon(allDayHidden ? "chevron-right" : "chevron-down", 12));
        fold.getStyleClass().add("calendar-fold");
        fold.setFocusTraversable(false);
        fold.setOnAction(e -> {
            allDayHidden = !allDayHidden;
            refresh();
        });
        javafx.scene.layout.Pane bandBox = allDayHidden ? new HBox(4, band, fold) : new VBox(2, fold, band);
        if (bandBox instanceof HBox line) {
            line.setAlignment(Pos.CENTER_RIGHT);
        }
        if (bandBox instanceof VBox column) {
            column.setAlignment(Pos.TOP_RIGHT);
        }
        bandBox.setMinWidth(HOUR_LABEL_WIDTH);
        bandBox.setPrefWidth(HOUR_LABEL_WIDTH);
        bandBox.setMaxWidth(HOUR_LABEL_WIDTH);
        bandBox.setPadding(new Insets(4, 6, 4, 0));
        band.setAlignment(Pos.TOP_RIGHT);
        band.setTextAlignment(javafx.scene.text.TextAlignment.RIGHT);
        WeekHead head = new WeekHead(bandBox);
        head.getStyleClass().add("calendar-week-head");

        VBox labels = new VBox();
        labels.setMinWidth(HOUR_LABEL_WIDTH);
        labels.setPrefWidth(HOUR_LABEL_WIDTH);
        for (int hour = 0; hour < 24; hour++) {
            Label text = new Label(settings().hour(hour));
            text.getStyleClass().add("calendar-time");
            text.setMinHeight(HOUR_HEIGHT);
            text.setPrefHeight(HOUR_HEIGHT);
            text.setAlignment(Pos.TOP_RIGHT);
            text.setMaxWidth(Double.MAX_VALUE);
            text.setPadding(new Insets(0, 6, 0, 0));
            labels.getChildren().add(text);
        }
        HBox body = new HBox(labels);

        for (LocalDate day : days) {
            List<CalendarEntry> ofDay = entries.getOrDefault(day, List.of());
            Label name = new Label(shortName(day.getDayOfWeek()) + " " + day.getDayOfMonth());
            name.getStyleClass().add("calendar-weekday");
            if (day.equals(CalendarSettings.today())) {
                name.getStyleClass().add("today");
            }
            name.setMaxWidth(Double.MAX_VALUE);
            VBox allDay = new VBox(3);
            allDay.setPadding(new Insets(3));
            allDay.setMinHeight(34);
            allDay.getStyleClass().addAll("calendar-day", "calendar-all-day");
            VBox.setVgrow(allDay, Priority.ALWAYS);
            allDay.setVisible(!allDayHidden);
            allDay.setManaged(!allDayHidden);
            ofDay.stream().filter(e -> e.time() == null).forEach(e -> allDay.getChildren().add(entry(e, false)));
            acceptDrops(allDay, day, null, true, true);
            VBox headColumn = new VBox(name, allDay);

            VBox slots = new VBox();
            for (int hour = 0; hour < 24; hour++) {
                Region slot = new Region();
                slot.setMinHeight(HOUR_HEIGHT);
                slot.setPrefHeight(HOUR_HEIGHT);
                slot.getStyleClass().add("calendar-hour");
                if (hour < settings().workStart() || hour >= settings().workEnd()) {
                    slot.getStyleClass().add("off-hours");
                }
                acceptDrops(slot, day, LocalTime.of(hour, 0), false, false);
                slots.getChildren().add(slot);
            }
            DayHours blocks = new DayHours();
            ofDay.stream().filter(e -> e.time() != null).forEach(e -> blocks.add(e, block(e, blocks)));
            createOnHours(slots, blocks, day);
            javafx.scene.layout.StackPane dayColumn = new javafx.scene.layout.StackPane(slots, blocks);
            if (day.equals(nowDay) && settings().nowLine()) {
                NowLine now = new NowLine();
                nowLines.add(now);
                dayColumn.getChildren().add(now);
            }
            dayColumn.setAlignment(Pos.TOP_LEFT);
            body.getChildren().add(equalColumn(dayColumn));
            head.add(headColumn, dayColumn);
        }
        ScrollPane scroll = new ScrollPane(body);
        scroll.setFitToWidth(true);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("calendar-scroll");
        // Open at the start of the working day of Configurações, with that hour whole on top.
        boolean[] placed = {false};
        javafx.beans.InvalidationListener toMorning = o -> {
            double view = scroll.getViewportBounds().getHeight();
            double room = body.getHeight() - view;
            if (!placed[0] && view > 0 && room > 0) {
                placed[0] = true;
                scroll.setVvalue(Math.min(1, settings().workStart() * HOUR_HEIGHT / room));
            }
        };
        scroll.viewportBoundsProperty().addListener(toMorning);
        body.heightProperty().addListener(toMorning);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return new VBox(head, scroll);
    }

    /** Minutes the week snaps to when a card is created or a block's end is dragged. */
    static final int SNAP = 15;
    private static final int DAY_MINUTES = 24 * 60;

    /** The minute of the day at that height of the hours, snapped to {@link #SNAP}. */
    static int minuteAt(double y, double hourHeight) {
        int minute = (int) Math.round(y / hourHeight * 60 / SNAP) * SNAP;
        return Math.max(0, Math.min(DAY_MINUTES - SNAP, minute));
    }

    private static LocalTime time(int minute) {
        return LocalTime.of(minute / 60, minute % 60);
    }

    private static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    /**
     * A click on an empty hour opens a new card at that time; a click and a drag draws the block
     * of the new card, from where the mouse was pressed to where it is let go, as in Google Calendar.
     */
    private void createOnHours(VBox slots, DayHours blocks, LocalDate day) {
        double[] pressed = {-1};
        Region ghost = new Region();
        ghost.getStyleClass().add("calendar-ghost");
        ghost.setMouseTransparent(true);
        ghost.setManaged(false);
        slots.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            pressed[0] = e.getButton() == MouseButton.PRIMARY ? e.getY() : -1;
        });
        slots.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, e -> {
            if (pressed[0] < 0 || Math.abs(e.getY() - pressed[0]) < 6) {
                return;
            }
            int from = minuteAt(Math.min(pressed[0], e.getY()), HOUR_HEIGHT);
            int to = Math.max(from + SNAP, minuteAt(Math.max(pressed[0], e.getY()), HOUR_HEIGHT));
            if (!blocks.getChildren().contains(ghost)) {
                blocks.getChildren().add(ghost);
            }
            ghost.resizeRelocate(2, from / 60.0 * HOUR_HEIGHT, Math.max(10, blocks.getWidth() - 4),
                    (to - from) / 60.0 * HOUR_HEIGHT);
            e.consume();
        });
        slots.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            if (pressed[0] < 0) {
                return;
            }
            double start = pressed[0];
            pressed[0] = -1;
            if (blocks.getChildren().remove(ghost)) {
                int from = minuteAt(Math.min(start, e.getY()), HOUR_HEIGHT);
                int to = Math.max(from + SNAP, minuteAt(Math.max(start, e.getY()), HOUR_HEIGHT));
                showCreator(slots, day, time(from), to >= DAY_MINUTES ? LocalTime.of(23, 59) : time(to),
                        e.getScreenX(), e.getScreenY());
            } else if (e.isStillSincePress()) {
                // A plain click: the hour under the mouse, to the half hour.
                int minute = Math.max(0, Math.min(DAY_MINUTES - 30, (int) (e.getY() / HOUR_HEIGHT * 2) * 30));
                showCreator(slots, day, time(minute), settings().endOf(time(minute)), e.getScreenX(), e.getScreenY());
            }
            e.consume();
        });
    }

    /** A date with a time on the week: a block as tall as it lasts, with an edge at the bottom to change its end. */
    private Region block(CalendarEntry entry, DayHours hours) {
        Label label = (Label) entry(entry, true);
        if (entry.end() != null) {
            label.setText((entry.done() ? "✓ " : "") + settings().time(entry.time()) + " – "
                    + settings().time(entry.end()) + "  " + entry.label());
        }
        label.setAlignment(Pos.TOP_LEFT);
        label.setMaxHeight(Double.MAX_VALUE);
        label.setWrapText(true);
        Region edge = new Region();
        edge.getStyleClass().add("calendar-block-edge");
        edge.setMinHeight(6);
        edge.setMaxHeight(6);
        edge.setMaxWidth(Double.MAX_VALUE);
        edge.setCursor(javafx.scene.Cursor.S_RESIZE);
        javafx.scene.layout.StackPane block = new javafx.scene.layout.StackPane(label, edge);
        javafx.scene.layout.StackPane.setAlignment(edge, Pos.BOTTOM_CENTER);
        block.getStyleClass().add("calendar-block");
        int start = minutes(entry.startThatDay());
        // The end when the edge was pressed: a click that moves nothing changes nothing, so a date
        // with no end, or one that ends on another day, keeps its end.
        int[] pressedEnd = {-1};
        edge.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            pressedEnd[0] = hours.end(block);
            e.consume();
        });
        edge.addEventHandler(javafx.scene.input.MouseEvent.DRAG_DETECTED, javafx.event.Event::consume);
        edge.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, e -> {
            double y = hours.sceneToLocal(e.getSceneX(), e.getSceneY()).getY();
            hours.setEnd(block, Math.max(start + SNAP, minuteAt(y, HOUR_HEIGHT)));
            e.consume();
        });
        edge.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            int end = hours.end(block);
            if (end != pressedEnd[0] && refuses(entry.day(), entry.startThatDay(),
                    end >= DAY_MINUTES ? LocalTime.of(23, 59) : time(end), entry.dateUid())) {
                hours.setEnd(block, pressedEnd[0]);
            } else if (end != pressedEnd[0]) {
                source.setDateEnd(entry.cardId(), entry.dateUid(), (int) ChronoUnit.DAYS.between(entry.start(), entry.day()),
                        end >= DAY_MINUTES ? LocalTime.of(23, 59) : time(end));
            }
            e.consume();
        });
        return block;
    }

    /**
     * The blocks of one day of the week, placed by their times: dates at the same time share the
     * width side by side.
     */
    /** A line across today's hours at the time now, with a dot where it starts, as Google Calendar draws it. */
    private static final class NowLine extends Pane {
        private final Region line = new Region();
        private final javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(5);

        NowLine() {
            getStyleClass().add("calendar-now");
            line.getStyleClass().add("calendar-now-line");
            dot.getStyleClass().add("calendar-now-dot");
            setMouseTransparent(true);
            setPickOnBounds(false);
            setMinHeight(24 * HOUR_HEIGHT);
            setPrefHeight(24 * HOUR_HEIGHT);
            getChildren().addAll(line, dot);
        }

        @Override
        protected void layoutChildren() {
            LocalTime now = CalendarSettings.now().toLocalTime();
            double y = (now.getHour() * 60 + now.getMinute() + now.getSecond() / 60.0) / 60.0 * HOUR_HEIGHT;
            line.resizeRelocate(0, y - 1, getWidth(), 2);
            dot.setCenterX(0);
            dot.setCenterY(y);
        }
    }

    private static final class DayHours extends Pane {

        private static final javafx.css.PseudoClass CONFLICT = javafx.css.PseudoClass.getPseudoClass("conflict");
        private final Map<Node, int[]> spans = new java.util.LinkedHashMap<>();

        DayHours() {
            setPickOnBounds(false);
            setMinHeight(24 * HOUR_HEIGHT);
            setPrefHeight(24 * HOUR_HEIGHT);
        }

        void add(CalendarEntry entry, Region block) {
            // A date over several days fills each day it covers, from its start to its end.
            int start = minutes(entry.startThatDay());
            int end = entry.endThatDay() == null ? start + settings().eventMinutes()
                    : Math.max(start + SNAP, minutes(entry.endThatDay()));
            spans.put(block, new int[]{start, Math.min(DAY_MINUTES, end)});
            getChildren().add(block);
        }

        int end(Node block) {
            return spans.get(block)[1];
        }

        void setEnd(Node block, int end) {
            spans.get(block)[1] = Math.min(DAY_MINUTES, end);
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            List<Map.Entry<Node, int[]>> sorted = spans.entrySet().stream()
                    .sorted(Comparator.comparingInt(e -> e.getValue()[0])).toList();
            // Lanes inside each group of blocks that overlap; the group shares the width.
            int i = 0;
            while (i < sorted.size()) {
                int groupEnd = sorted.get(i).getValue()[1];
                int j = i + 1;
                while (j < sorted.size() && sorted.get(j).getValue()[0] < groupEnd) {
                    groupEnd = Math.max(groupEnd, sorted.get(j).getValue()[1]);
                    j++;
                }
                List<Integer> laneEnds = new java.util.ArrayList<>();
                int[] lanes = new int[j - i];
                for (int k = i; k < j; k++) {
                    int[] span = sorted.get(k).getValue();
                    int lane = 0;
                    while (lane < laneEnds.size() && laneEnds.get(lane) > span[0]) {
                        lane++;
                    }
                    if (lane == laneEnds.size()) {
                        laneEnds.add(span[1]);
                    } else {
                        laneEnds.set(lane, span[1]);
                    }
                    lanes[k - i] = lane;
                }
                double width = (getWidth() - 4) / laneEnds.size();
                // Two dates at the same time: Destacar of Configurações marks them.
                boolean conflict = laneEnds.size() > 1 && CalendarSettings.HIGHLIGHT.equals(settings().overlap());
                for (int k = i; k < j; k++) {
                    sorted.get(k).getKey().pseudoClassStateChanged(CONFLICT, conflict);
                    int[] span = sorted.get(k).getValue();
                    double top = span[0] / 60.0 * HOUR_HEIGHT;
                    double height = Math.max(22, (span[1] - span[0]) / 60.0 * HOUR_HEIGHT - 2);
                    sorted.get(k).getKey().resizeRelocate(2 + lanes[k - i] * width, top, Math.max(10, width - 2), height);
                }
                i = j;
            }
        }
    }

    /** Columns that all grow alike share the width equally. */
    /**
     * The header of the week: each day sits over the column of its hours, measured where that
     * column really is, so the border of a day in the header is the border of its hours.
     */
    static final class WeekHead extends javafx.scene.layout.Pane {
        private final Region band;
        private final List<Region> columns = new java.util.ArrayList<>();
        private final List<Region> under = new java.util.ArrayList<>();

        WeekHead(Region band) {
            this.band = band;
            getChildren().add(band);
        }

        void add(Region column, Region hours) {
            columns.add(column);
            under.add(hours);
            getChildren().add(column);
            hours.boundsInParentProperty().addListener((o, a, b) -> requestLayout());
            hours.localToSceneTransformProperty().addListener((o, a, b) -> requestLayout());
        }

        /** Where the column of hours is, left and width, in the header. */
        private double[] place(int index) {
            Region hours = under.get(index);
            if (hours.getScene() == null || getScene() == null) {
                double width = (getWidth() - HOUR_LABEL_WIDTH) / Math.max(1, columns.size());
                return new double[]{HOUR_LABEL_WIDTH + index * width, width};
            }
            javafx.geometry.Bounds box = hours.localToScene(hours.getLayoutBounds());
            double left = sceneToLocal(box.getMinX(), 0).getX();
            double right = sceneToLocal(box.getMaxX(), 0).getX();
            return new double[]{left, right - left};
        }

        /** The band starts with the cells of Dia todo, under the names of the days. */
        private double bandTop() {
            if (!columns.isEmpty() && columns.getFirst() instanceof javafx.scene.layout.Pane column
                    && !column.getChildren().isEmpty() && column.getChildren().getFirst() instanceof Region name) {
                return name.prefHeight(-1);
            }
            return 0;
        }

        @Override
        protected double computePrefHeight(double width) {
            double tallest = bandTop() + band.prefHeight(HOUR_LABEL_WIDTH);
            for (int i = 0; i < columns.size(); i++) {
                tallest = Math.max(tallest, columns.get(i).prefHeight(Math.max(60, place(i)[1])));
            }
            return tallest;
        }

        @Override
        protected double computeMinHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        protected void layoutChildren() {
            double height = getHeight();
            double first = columns.isEmpty() ? HOUR_LABEL_WIDTH : place(0)[0];
            double top = bandTop();
            band.resizeRelocate(0, top, Math.max(0, first), Math.max(0, height - top));
            for (int i = 0; i < columns.size(); i++) {
                double[] at = place(i);
                Region column = columns.get(i);
                column.resizeRelocate(at[0], 0, Math.max(0, at[1]), height);
            }
        }
    }

    private static Region equalColumn(Region column) {
        column.setMinWidth(60);
        column.setPrefWidth(0);
        column.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(column, Priority.ALWAYS);
        return column;
    }
}

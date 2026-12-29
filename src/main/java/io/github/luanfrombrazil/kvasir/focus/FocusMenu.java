package io.github.luanfrombrazil.kvasir.focus;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.IntConsumer;

/** The menu of the tomato: the clock with the session being built, or the one under way. */
final class FocusMenu extends HBox {

    private static final int STEP = 5;
    /** The width of the column beside the clock. */
    private static final double COLUMN = 176;

    /** Receives what the user does. */
    interface Host {
        void changed(FocusSettings settings);

        void start();

        void pauseOrResume();

        void end();

        void editQuestions();
    }

    private final Host host;
    private final FocusClock clock = new FocusClock();
    private final Label title = label("", "focus-title");
    private final Label until = label("", "focus-mono");
    private final Label left = label("", "focus-left");
    private final Label held = label("", "focus-held");
    private final Button pause = new Button();
    private FocusSettings settings;
    private FocusSession session;
    private boolean advanced;

    FocusMenu(Host host) {
        this.host = host;
        getStyleClass().add("focus-menu");
        pause.setMinWidth(84);
        pause.setOnAction(e -> host.pauseOrResume());
        held.setGraphic(Icons.icon("clock", 20));
    }

    /** Shows the session under way, or the one to build when there is none. */
    void show(FocusSettings value, FocusSession current, int waiting) {
        boolean same = current != null && current == session;
        settings = value;
        session = current;
        if (current == null) {
            clock.draw(value.blocks(), -1);
            build();
            return;
        }
        if (!same) {
            getChildren().setAll(clock, underWay());
        }
        clock.draw(current.blocks(), current.elapsedMinutes());
        title.setText(current.title());
        long seconds = Math.max(0, (current.left().toMillis() + 999) / 1000);
        left.setText("%02d:%02d".formatted(seconds / 60, seconds % 60));
        until.setText(current.running() ? "até " + LocalDateTime.now().plusSeconds(seconds)
                .format(DateTimeFormatter.ofPattern("HH:mm")) : "");
        held.setText(waiting + (waiting == 1 ? " aviso na pausa" : " avisos na pausa"));
        held.setVisible(waiting > 0);
        pause.setText(current.running() ? "Pausar" : current.waiting() ? "Iniciar" : "Continuar");
    }

    private Node underWay() {
        HBox head = new HBox(title, space(), until);
        head.setAlignment(Pos.CENTER_LEFT);
        Button end = new Button("Encerrar");
        end.getStyleClass().add("quiet-button");
        end.setOnAction(e -> host.end());
        HBox buttons = new HBox(12, pause, end);
        buttons.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(8, head, left, held, buttons);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(COLUMN);
        box.setMaxWidth(COLUMN);
        HBox.setMargin(box, new Insets(0, 12, 0, 0));
        return box;
    }

    private void build() {
        TextField minutes = new TextField(String.valueOf(settings.total()));
        minutes.getStyleClass().add("focus-minutes");
        minutes.setPrefWidth(width(minutes.getText()));
        minutes.textProperty().addListener((o, was, now) -> minutes.setPrefWidth(width(now)));
        minutes.setOnAction(e -> host.changed(settings.withTotal(number(minutes))));
        Button more = arrow("chevron-up", "Mais minutos", () ->
                host.changed(settings.withTotal((number(minutes) / STEP + 1) * STEP)));
        Button less = arrow("chevron-down", "Menos minutos", () ->
                host.changed(settings.withTotal((number(minutes) - 1) / STEP * STEP)));
        VBox arrows = new VBox(more, less);
        arrows.getStyleClass().add("focus-arrows");
        HBox box = new HBox(4, minutes, label("min", "focus-mono"), space(), arrows);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("focus-box");
        CheckBox skip = new CheckBox("Pular pausas curtas");
        skip.setSelected(settings.skipShort());
        skip.setOnAction(e -> host.changed(settings.withFlags(skip.isSelected(), settings.autoBreaks(),
                settings.autoFocus(), settings.questionnaire(), settings.sound())));
        Button start = new Button("Iniciar foco");
        start.getStyleClass().add("primary-button");
        start.setMaxWidth(Double.MAX_VALUE);
        start.setOnAction(e -> {
            host.changed(settings.withTotal(number(minutes)));
            host.start();
        });
        VBox setup = new VBox(10, label("Foco", "focus-title"), box, skip, start);
        setup.setMinWidth(COLUMN);
        setup.setMaxWidth(COLUMN);
        getChildren().setAll(clock, setup);
        if (advanced) {
            getChildren().add(advancedColumn());
        }
        Button side = new Button();
        side.setGraphic(Icons.icon(advanced ? "chevron-left" : "chevron-right", 16));
        side.setAccessibleText(advanced ? "Fechar opções avançadas" : "Opções avançadas");
        side.getStyleClass().add("focus-side");
        side.setMaxHeight(Double.MAX_VALUE);
        side.setOnAction(e -> {
            advanced = !advanced;
            build();
        });
        getChildren().add(side);
    }

    private Node advancedColumn() {
        FocusSettings s = settings;
        VBox column = new VBox(8, label("Avançado", "focus-title"),
                stepper("Foco", s.focus(), "min", STEP, v -> times(v, s.shortBreak(), s.longBreak(), s.longEvery())),
                stepper("Pausa curta", s.shortBreak(), "min", 1, v -> times(s.focus(), v, s.longBreak(), s.longEvery())),
                stepper("Pausa longa", s.longBreak(), "min", STEP, v -> times(s.focus(), s.shortBreak(), v, s.longEvery())),
                stepper("Pausa longa a cada", s.longEvery(), "focos", 1, v -> times(s.focus(), s.shortBreak(), s.longBreak(), v)));
        CheckBox breaks = toggle(s.autoBreaks());
        CheckBox focus = toggle(s.autoFocus());
        CheckBox ask = toggle(s.questionnaire());
        CheckBox sound = toggle(s.sound());
        for (CheckBox box : new CheckBox[]{breaks, focus, ask, sound}) {
            box.setOnAction(e -> host.changed(settings.withFlags(settings.skipShort(), breaks.isSelected(),
                    focus.isSelected(), ask.isSelected(), sound.isSelected())));
        }
        Hyperlink edit = new Hyperlink("Editar perguntas");
        edit.setOnAction(e -> host.editQuestions());
        column.getChildren().addAll(row("Começar pausas sozinho", breaks), row("Começar focos sozinho", focus),
                row("Questionário no fim", ask), row("Som ao trocar", sound), edit);
        column.getStyleClass().add("focus-advanced");
        return column;
    }

    private void times(int focus, int shortBreak, int longBreak, int every) {
        host.changed(settings.withTimes(focus, shortBreak, longBreak, every));
    }

    private static CheckBox toggle(boolean on) {
        CheckBox box = new CheckBox();
        box.getStyleClass().add("switch");
        box.setSelected(on);
        return box;
    }

    private static HBox stepper(String name, int value, String unit, int step, IntConsumer change) {
        Button less = new Button("−");
        less.setAccessibleText("Menos: " + name);
        less.setOnAction(e -> change.accept(Math.max(1, (value - 1) / step * step)));
        Button more = new Button("+");
        more.setAccessibleText("Mais: " + name);
        more.setOnAction(e -> change.accept((value / step + 1) * step));
        HBox number = new HBox(3, label(String.valueOf(value), "focus-value"), label(unit, "focus-mono"));
        number.setAlignment(Pos.CENTER);
        HBox.setHgrow(number, Priority.ALWAYS);
        HBox box = new HBox(less, number, more);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("focus-stepper");
        return row(name, box);
    }

    private static HBox row(String name, Node control) {
        HBox row = new HBox(new Label(name), space(), control);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Pane space() {
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    private static Button arrow(String icon, String name, Runnable action) {
        Button button = new Button();
        button.setGraphic(Icons.icon(icon, 16));
        button.setAccessibleText(name);
        button.setFocusTraversable(false);
        button.setOnAction(e -> action.run());
        return button;
    }

    private static double width(String text) {
        return text.length() > 2 ? 58 : 44;
    }

    private int number(TextField field) {
        try {
            return Integer.parseInt(field.getText().strip());
        } catch (NumberFormatException e) {
            return settings.total();
        }
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }
}

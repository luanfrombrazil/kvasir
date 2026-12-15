package io.github.luanfrombrazil.secondbrain.reminder;

import io.github.luanfrombrazil.secondbrain.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.function.Consumer;

/** A loose reminder opened to change it, finish it or take it out. */
public final class ReminderBox extends VBox {

    /** @param save receives the reminder as it is left, or null to take it out; not called by Cancelar */
    public ReminderBox(Reminder reminder, Consumer<Reminder> save, Runnable close) {
        getStyleClass().add("app-dialog");
        io.github.luanfrombrazil.secondbrain.ui.FormTab.install(this);
        Label title = new Label("Lembrete", Icons.icon("clock", 18));
        title.getStyleClass().add("app-dialog-title");
        TextField text = new TextField(reminder.text());
        DatePicker day = new DatePicker(reminder.at().toLocalDate());
        TextField time = new TextField(reminder.at().toLocalTime().toString());
        time.setPromptText("hh:mm");
        time.setPrefWidth(70);
        HBox when = new HBox(8, day, time);
        when.setAlignment(Pos.CENTER_LEFT);
        Button delete = quiet("Apagar");
        delete.setOnAction(e -> {
            close.run();
            save.accept(null);
        });
        Button finish = quiet(reminder.done() ? "Reabrir" : "Concluir");
        finish.setOnAction(e -> {
            close.run();
            save.accept(reminder.withDone(!reminder.done()));
        });
        Button ok = new Button("Salvar");
        ok.getStyleClass().add("primary-button");
        ok.setDefaultButton(true);
        ok.setOnAction(e -> {
            Reminder changed = text.getText().isBlank() ? reminder : reminder.withText(text.getText().strip());
            if (day.getValue() != null) {
                LocalTime at = parse(time.getText(), reminder.at().toLocalTime());
                if (!day.getValue().atTime(at).equals(reminder.at())) {
                    changed = changed.moved(day.getValue().atTime(at));
                }
            }
            close.run();
            save.accept(changed);
        });
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox buttons = new HBox(8, delete, space, finish, ok);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        buttons.getStyleClass().add("app-dialog-buttons");
        getChildren().setAll(title, text, when, buttons);
    }

    private static LocalTime parse(String text, LocalTime fallback) {
        try {
            String strict = text.strip().length() == 4 ? "0" + text.strip() : text.strip();
            return LocalTime.parse(strict);
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    private static Button quiet(String name) {
        Button button = new Button(name);
        button.getStyleClass().add("quiet-button");
        return button;
    }
}

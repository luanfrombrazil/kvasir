package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.AlarmText;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A seção Datas do editor do card (5.8): cada data com nome, dia, hora, avisos e repetição, e o calendário que escolhe o dia de uma nova. */
final class DatesSection implements PropertySection {

    private final CardEditorPane pane;

    DatesSection(CardEditorPane pane) {
        this.pane = pane;
    }

    /** Each date has a name, a day and an optional time (5.8); a click on it opens its fields. */
    @Override
    public String key() {
        return "dates";
    }

    @Override
    public PropertyKind<?> kind() {
        return PropertyKind.DATE;
    }

    @Override
    public Node draw() {
        List<DateProperty> dates = pane.card.properties().stream()
                .filter(DateProperty.class::isInstance).map(DateProperty.class::cast).toList();
        VBox section = pane.section("Datas", dates.isEmpty() ? "" : String.valueOf(dates.size()));
        for (DateProperty date : dates) {
            Label name = new Label(date.name().isBlank() ? "Data" : date.name());
            name.getStyleClass().add("row-title");
            String when = io.github.luanfrombrazil.kvasir.property.DateText.describe(date);
            Label detail = new Label(when);
            detail.getStyleClass().add("row-detail");
            detail.setWrapText(true);
            VBox text = new VBox(1, name, detail);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button remove = pane.removeButton(() -> pane.apply(() -> pane.editor.removeDate(pane.card, date.uid())));
            HBox row = new HBox(10, Icons.icon("calendar", 16), text, remove);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            row.setOnMouseClicked(e -> {
                pane.editingDate = date.uid().equals(pane.editingDate) ? null : date.uid();
                pane.refresh();
            });
            section.getChildren().add(row);
            if (date.uid().equals(pane.editingDate)) {
                section.getChildren().add(dateFields(date));
            }
        }
        if (pickingDate) {
            section.getChildren().add(newDatePicker());
        } else {
            Button add = pane.addButton("Adicionar data");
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
    void pickNewDate() {
        pickingDate = true;
        pane.folded.remove("dates");
        pane.refresh();
        javafx.application.Platform.runLater(() -> {
            if (pane.box.lookup("#dates-new") instanceof DatePicker picker && picker.getScene() != null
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
                pane.editingDate = date.uid();
                pane.apply(() -> pane.editor.addDate(pane.card, date));
                pane.refresh();
                focusDateName();
            }
        });
        picker.setOnHidden(e -> javafx.application.Platform.runLater(() -> {
            if (pickingDate && picker.getValue() == null) {
                pickingDate = false;
                pane.refresh();
            }
        }));
        picker.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE && !picker.isShowing()) {
                pickingDate = false;
                pane.refresh();
                e.consume();
            }
        });
        return picker;
    }

    /** The name of the date being edited takes the keyboard, all selected, to be typed over. */
    private void focusDateName() {
        javafx.application.Platform.runLater(() -> {
            if (pane.box.lookup("#dates-field") instanceof TextField name) {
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
            HBox row = new HBox(6, text, pane.removeButton(() -> pane.apply(() -> pane.editor.updateDate(pane.card, date.withAlarms(
                    date.alarms().stream().filter(m -> m != minutes).toList())))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            rows.getChildren().add(row);
        }
        Button add = pane.addButton("Adicionar aviso");
        add.setOnAction(e -> {
            javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
            for (int minutes : DateProperty.alarmChoices(date.allDay())) {
                if (!date.alarms().contains(minutes)) {
                    javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(AlarmText.describe(minutes, date.allDay()));
                    item.setOnAction(a -> {
                        List<Integer> all = new ArrayList<>(date.alarms());
                        all.add(minutes);
                        pane.apply(() -> pane.editor.updateDate(pane.card, date.withAlarms(all)));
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
        pane.commitOnEnterOrLeave(name, text -> {
            if (!text.strip().equals(date.name())) {
                pane.apply(() -> pane.editor.updateDate(pane.card, date.withName(text.strip())));
            }
        });
        DatePicker day = new DatePicker(date.day());
        day.setId("date-day");
        day.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(day, Priority.ALWAYS);
        day.setOnAction(e -> {
            if (day.getValue() != null && !day.getValue().equals(date.day())) {
                pane.apply(() -> pane.editor.updateDate(pane.card, date.movedTo(day.getValue())));
            }
        });
        TextField time = new TextField(date.time() == null ? "" : date.time().toString());
        time.setPromptText("hh:mm");
        time.setPrefWidth(64);
        time.setMinWidth(64);
        pane.commitOnEnterOrLeave(time, text -> {
            java.time.LocalTime parsed = parseTime(text);
            if (text.isBlank() ? date.time() != null : parsed != null && !parsed.equals(date.time())) {
                pane.apply(() -> pane.editor.updateDate(pane.card, date.withTime(text.isBlank() ? null : parsed)));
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
        io.github.luanfrombrazil.kvasir.property.RecurrenceRule rule =
                io.github.luanfrombrazil.kvasir.property.RecurrenceRule.parse(date.recurrence());
        Consumer<io.github.luanfrombrazil.kvasir.property.RecurrenceRule> save = next -> pane.apply(() ->
                pane.editor.updateDate(pane.card, date.withRecurrence(next == null ? null : next.toRule())));
        List<CardEditorPane.Choice> frequencies = new ArrayList<>(pane.REPEATS);
        String current = rule == null ? date.recurrence() : "FREQ=" + rule.frequency();
        if (rule == null && date.recurrence() != null) {
            frequencies.add(new CardEditorPane.Choice(date.recurrence(), date.recurrence()));
        }
        ComboBox<CardEditorPane.Choice> frequency = pane.combo(frequencies, current, chosen -> {
            if (chosen == null) {
                save.accept(null);
            } else if (io.github.luanfrombrazil.kvasir.property.RecurrenceRule.FREQUENCIES.contains(chosen.replace("FREQ=", ""))) {
                String next = chosen.substring("FREQ=".length());
                var changed = rule == null
                        ? io.github.luanfrombrazil.kvasir.property.RecurrenceRule.every(next)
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
        List<CardEditorPane.Choice> endings = List.of(new CardEditorPane.Choice("never", "Termina: nunca"), new CardEditorPane.Choice("count", "Termina depois de"),
                new CardEditorPane.Choice("until", "Termina em"));
        String ending = rule.count() != null ? "count" : rule.until() != null ? "until" : "never";
        ComboBox<CardEditorPane.Choice> end = pane.combo(endings, ending, chosenEnd -> {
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
        io.github.luanfrombrazil.kvasir.property.RecurrenceRule parsed =
                io.github.luanfrombrazil.kvasir.property.RecurrenceRule.parse(rule);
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
}

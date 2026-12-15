package io.github.luanfrombrazil.secondbrain.focus;

import io.github.luanfrombrazil.secondbrain.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The box with the questions at the end of a session, and the one to edit them. */
final class FocusQuestionnaire extends VBox {

    private FocusQuestionnaire(String title) {
        io.github.luanfrombrazil.secondbrain.ui.FormTab.install(this);
        Label name = new Label(title, Icons.icon("tomato", 18));
        name.getStyleClass().add("app-dialog-title");
        getChildren().add(name);
        getStyleClass().add("app-dialog");
    }

    /** @param done receives the answers given, none when skipped */
    static FocusQuestionnaire ask(String summary, List<FocusQuestion> questions, Consumer<List<FocusStore.Answer>> done) {
        FocusQuestionnaire box = new FocusQuestionnaire("Como foi a sessão?");
        Label detail = new Label(summary);
        detail.getStyleClass().add("focus-mono");
        box.getChildren().add(detail);
        List<Supplier<FocusStore.Answer>> answers = new ArrayList<>();
        for (FocusQuestion question : questions) {
            Label text = new Label(question.text());
            text.getStyleClass().add("focus-question");
            box.getChildren().addAll(text, answer(question, answers));
        }
        box.buttons("Pular", () -> done.accept(List.of()),
                () -> done.accept(answers.stream().map(Supplier::get).filter(Objects::nonNull).toList()));
        return box;
    }

    private static Node answer(FocusQuestion question, List<Supplier<FocusStore.Answer>> answers) {
        if (question.type() == FocusQuestion.Type.TEXT) {
            TextArea area = new TextArea();
            area.setPromptText("Opcional");
            area.setPrefRowCount(2);
            area.setWrapText(true);
            answers.add(() -> area.getText().isBlank() ? null : new FocusStore.Answer(question, area.getText().strip()));
            return area;
        }
        boolean scale = question.type() == FocusQuestion.Type.SCALE;
        ToggleGroup group = new ToggleGroup();
        FlowPane row = new FlowPane(8, 8);
        for (String option : scale ? List.of("1", "2", "3", "4", "5") : question.options()) {
            ToggleButton button = new ToggleButton(option);
            button.setToggleGroup(group);
            button.setAccessibleText(question.text() + " " + option);
            button.getStyleClass().add(scale ? "focus-scale" : "focus-option");
            row.getChildren().add(button);
        }
        answers.add(() -> group.getSelectedToggle() instanceof ToggleButton chosen
                ? new FocusStore.Answer(question, scale ? (Object) Integer.valueOf(chosen.getText()) : chosen.getText())
                : null);
        return row;
    }

    /** @param done receives the questions as they are left, or null when cancelled */
    static FocusQuestionnaire edit(List<FocusQuestion> questions, Consumer<List<FocusQuestion>> done) {
        FocusQuestionnaire box = new FocusQuestionnaire("Perguntas");
        VBox rows = new VBox(10);
        questions.forEach(question -> rows.getChildren().add(new Row(question, rows)));
        Button add = new Button("Pergunta", Icons.icon("plus", 14));
        add.setOnAction(e -> {
            Row row = new Row(new FocusQuestion("", FocusQuestion.Type.SCALE, List.of()), rows);
            rows.getChildren().add(row);
            row.text.requestFocus();
        });
        box.getChildren().addAll(rows, add);
        box.buttons("Cancelar", () -> done.accept(null), () -> done.accept(rows.getChildren().stream()
                .map(row -> ((Row) row).question()).filter(Objects::nonNull).toList()));
        return box;
    }

    private static final class Row extends VBox {

        private final TextField text = new TextField();
        private final ChoiceBox<FocusQuestion.Type> type = new ChoiceBox<>();
        private final TextField options = new TextField();

        Row(FocusQuestion question, VBox rows) {
            super(6);
            text.setText(question.text());
            text.setPromptText("Pergunta");
            HBox.setHgrow(text, Priority.ALWAYS);
            type.getItems().setAll(FocusQuestion.Type.values());
            type.setValue(question.type());
            type.setMinWidth(130);
            options.setText(String.join(", ", question.options()));
            options.setPromptText("Opções, separadas por vírgula");
            options.visibleProperty().bind(type.valueProperty().isEqualTo(FocusQuestion.Type.OPTIONS));
            options.managedProperty().bind(options.visibleProperty());
            Button remove = new Button();
            remove.setGraphic(Icons.icon("close", 14));
            remove.getStyleClass().add("icon-button");
            remove.setAccessibleText("Tirar pergunta");
            remove.setOnAction(e -> rows.getChildren().remove(this));
            HBox line = new HBox(6, text, type, remove);
            line.setAlignment(Pos.CENTER_LEFT);
            getChildren().setAll(line, options);
        }

        /** Null for a row left without its text, or without the options it needs. */
        FocusQuestion question() {
            boolean choices = type.getValue() == FocusQuestion.Type.OPTIONS;
            List<String> list = choices ? Arrays.stream(options.getText().split(",")).map(String::strip)
                    .filter(s -> !s.isEmpty()).toList() : List.of();
            return text.getText().isBlank() || choices && list.isEmpty() ? null
                    : new FocusQuestion(text.getText().strip(), type.getValue(), list);
        }
    }

    private void buttons(String no, Runnable onNo, Runnable onSave) {
        Button skip = new Button(no);
        skip.getStyleClass().add("quiet-button");
        skip.setOnAction(e -> onNo.run());
        Button save = new Button("Salvar");
        save.getStyleClass().add("primary-button");
        save.setOnAction(e -> onSave.run());
        HBox row = new HBox(8, skip, save);
        row.setAlignment(Pos.CENTER_RIGHT);
        row.getStyleClass().add("app-dialog-buttons");
        getChildren().add(row);
    }
}

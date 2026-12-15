package io.github.luanfrombrazil.secondbrain.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The one dialog of the app (Figma, Telas, Diálogo — Adicionar arquivo): a dark panel with no
 * frame of the system, its title and an x on top, a text or anything else in the middle, and the
 * buttons at the bottom right: the main one in the accent color (red when it deletes), the others
 * neutral. Enter is the main button, Esc and the x give no answer.
 */
public final class AppDialog {

    /** How a button looks: the main answer, a neutral one, or the main answer that deletes. */
    public enum Kind { PRIMARY, SECONDARY, DANGER }

    private final Stage stage = new Stage(StageStyle.TRANSPARENT);
    private final VBox body = new VBox(12);
    private final HBox buttons = new HBox(8);
    private final List<Button> all = new ArrayList<>();
    private final Label title = new Label();
    private String answer;
    private Button main;
    private Consumer<String> onAnswer;

    /** @param owner the window it stands over, or null */
    public AppDialog(Window owner, String title) {
        this.title.setText(title);
        this.title.getStyleClass().add("app-dialog-title");
        Button close = new Button(null, Icons.icon("close", 14));
        close.getStyleClass().addAll("icon-button", "app-dialog-close");
        close.setFocusTraversable(false);
        close.setOnAction(e -> answer(null));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox head = new HBox(8, this.title, space, close);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("app-dialog-head");
        WindowFrame.makeDraggable(head);
        Pane gap = new Pane();
        HBox.setHgrow(gap, Priority.ALWAYS);
        buttons.getChildren().add(gap);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        buttons.getStyleClass().add("app-dialog-buttons");
        body.getStyleClass().add("app-dialog-body");
        VBox panel = new VBox(16, head, body, buttons);
        panel.getStyleClass().add("app-dialog");
        panel.setPrefWidth(480);
        panel.setMaxWidth(480);
        // A margin of transparent window around the panel, for its shadow.
        StackPane root = new StackPane(panel);
        root.getStyleClass().add("app-dialog-root");
        FormTab.install(root);
        Scene scene = new Scene(root, Color.TRANSPARENT);
        if (owner != null && owner.getScene() != null) {
            scene.getStylesheets().addAll(owner.getScene().getStylesheets());
        }
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                answer(null);
            } else if (e.getCode() == KeyCode.ENTER && main != null && !main.isDisabled()
                    && !(scene.getFocusOwner() instanceof Button focused && focused != main)) {
                e.consume();
                main.fire();
            }
        });
        stage.setScene(scene);
        stage.setTitle(title);
        if (owner != null) {
            stage.initOwner(owner);
            stage.initModality(Modality.WINDOW_MODAL);
        }
        stage.setOnHidden(e -> {
            if (onAnswer != null) {
                Consumer<String> then = onAnswer;
                onAnswer = null;
                then.accept(answer);
            }
        });
    }

    /** The text under the title. */
    public AppDialog text(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("app-dialog-text");
        body.getChildren().add(label);
        return this;
    }

    /** Anything else in the middle: a field, choices, a check box. */
    public AppDialog content(Node node) {
        body.getChildren().add(node);
        return this;
    }

    /**
     * A button, in the order given, at the bottom right. The first PRIMARY or DANGER one is the main
     * answer, which Enter gives.
     *
     * @param id what {@link #showAndWait()} answers when it is chosen
     */
    public Button button(String id, String text, Kind kind) {
        Button button = new Button(text);
        button.getStyleClass().add(switch (kind) {
            case PRIMARY -> "app-dialog-primary";
            case SECONDARY -> "app-dialog-secondary";
            case DANGER -> "app-dialog-danger";
        });
        button.setOnAction(e -> answer(id));
        if (kind != Kind.SECONDARY && main == null) {
            main = button;
            button.setDefaultButton(false);
        }
        all.add(button);
        buttons.getChildren().add(button);
        return button;
    }

    /** The common Cancelar, neutral, that gives no answer. */
    public Button cancel() {
        Button button = button(null, "Cancelar", Kind.SECONDARY);
        button.setOnAction(e -> answer(null));
        return button;
    }

    /** Waits for the answer: the id of the button chosen, or empty when closed with Esc, x or Cancelar. */
    public Optional<String> showAndWait() {
        prepare();
        stage.showAndWait();
        return Optional.ofNullable(answer);
    }

    /** Shows it without waiting, for where a dialog cannot block; the answer comes when it closes. */
    public void show(Consumer<String> onAnswer) {
        this.onAnswer = onAnswer;
        prepare();
        stage.show();
    }

    public boolean isShowing() {
        return stage.isShowing();
    }

    /** Closes it with that answer, as a click on its button would. */
    public void answer(String id) {
        answer = id;
        stage.hide();
    }

    /** For tests: the window of the dialog. */
    public Stage stage() {
        return stage;
    }

    /** For tests: the buttons, in order. */
    public List<Button> buttons() {
        return List.copyOf(all);
    }

    private void prepare() {
        answer = null;
        stage.sizeToScene();
        Window owner = stage.getOwner();
        if (owner != null) {
            stage.setOnShown(e -> {
                stage.setX(owner.getX() + (owner.getWidth() - stage.getWidth()) / 2);
                stage.setY(owner.getY() + (owner.getHeight() - stage.getHeight()) / 3);
            });
        }
        Node focus = body.lookup(".text-field");
        javafx.application.Platform.runLater(() -> (focus != null ? focus : main != null ? main
                : all.isEmpty() ? body : all.getLast()).requestFocus());
    }
}

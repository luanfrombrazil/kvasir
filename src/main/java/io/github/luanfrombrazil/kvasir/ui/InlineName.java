package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;

import java.util.function.Consumer;

/**
 * A name typed right where the new item will be, as "New file" in VS Code: Enter creates it,
 * Esc or a click elsewhere gives up. Nothing is created from an empty name.
 */
public final class InlineName {

    private InlineName() {
    }

    /**
     * @param prompt   the grey text of the empty field
     * @param create   receives the name, stripped, when Enter is pressed on a name
     * @param finished runs once the field is done, created or not, so the caller can take it away
     */
    public static TextField field(String prompt, Consumer<String> create, Runnable finished) {
        TextField field = new TextField();
        field.setPromptText(prompt);
        field.getStyleClass().add("inline-name");
        boolean[] done = new boolean[1];
        Runnable finish = () -> {
            if (!done[0]) {
                done[0] = true;
                finished.run();
            }
        };
        field.setOnAction(e -> {
            String name = field.getText().strip();
            if (done[0]) {
                return;
            }
            if (name.isEmpty()) {
                finish.run();
                return;
            }
            done[0] = true;
            create.accept(name);
            finished.run();
        });
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                finish.run();
            }
        });
        field.focusedProperty().addListener((o, was, focused) -> {
            if (!focused) {
                finish.run();
            }
        });
        Platform.runLater(field::requestFocus);
        return field;
    }

    /**
     * The name of something that already exists, edited in place as a new file in Windows: the
     * name comes all selected, Enter or a click elsewhere keeps what was typed, Esc keeps the old
     * name. Nothing changes with an empty name or the same one.
     *
     * @param renamed  receives the new name, stripped
     * @param finished runs once the field is done, renamed or not, so the caller can take it away
     */
    public static TextField rename(String current, Consumer<String> renamed, Runnable finished) {
        TextField field = new TextField(current);
        field.getStyleClass().addAll("inline-name", "rename-field");
        boolean[] done = new boolean[1];
        Runnable keep = () -> {
            if (done[0]) {
                return;
            }
            done[0] = true;
            String name = field.getText() == null ? "" : field.getText().strip();
            if (!name.isEmpty() && !name.equals(current)) {
                renamed.accept(name);
            }
            finished.run();
        };
        field.setOnAction(e -> keep.run());
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                if (!done[0]) {
                    done[0] = true;
                    finished.run();
                }
            }
        });
        field.focusedProperty().addListener((o, was, focused) -> {
            if (!focused) {
                // A field moved to another row loses the focus for a moment: only a real click
                // elsewhere ends it.
                Platform.runLater(() -> {
                    if (field.isFocused() || done[0]) {
                        return;
                    }
                    javafx.scene.Node owner = field.getScene() == null ? null : field.getScene().getFocusOwner();
                    if (field.getScene() != null && (owner == null || owner instanceof javafx.scene.control.TreeView<?>
                            || owner instanceof javafx.scene.control.ListView<?>)) {
                        field.requestFocus();
                    } else {
                        keep.run();
                    }
                });
            }
        });
        Platform.runLater(() -> {
            field.requestFocus();
            field.selectAll();
        });
        return field;
    }
}

package io.github.luanfrombrazil.secondbrain.deck;

import io.github.luanfrombrazil.secondbrain.flashcard.FlashcardType;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.function.Consumer;

/**
 * The window that creates flashcards (E1, 5.11): the fields of the type and the preview. Adicionar
 * (Ctrl+Enter) puts the flashcard in the deck and clears the fields for the next one, of the same
 * type; the window stays open until Esc. No counter of the ones added.
 */
public final class FlashcardWindow {

    private final Stage stage = new Stage();
    private final FlashcardEditor editor;
    private final Consumer<Flashcard> add;

    public FlashcardWindow(Window owner, String deckName, FlashcardEditor.Pictures pictures, Consumer<Flashcard> add,
                           String stylesheet) {
        this.add = add;
        this.editor = new FlashcardEditor(pictures, null);
        editor.edit(new Flashcard());
        Button done = new Button("Adicionar");
        done.getStyleClass().add("primary-button");
        done.setOnAction(e -> addCurrent());
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox footer = new HBox(space, done);
        footer.setAlignment(Pos.CENTER_RIGHT);
        ScrollPane scroll = new ScrollPane(editor);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("shelf-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox root = new VBox(16, scroll, footer);
        root.setPadding(new Insets(20));
        root.getStyleClass().addAll("deck-page", "flashcard-window");
        Scene scene = new Scene(root, 560, 640);
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet);
        }
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.ENTER, KeyCombination.SHORTCUT_DOWN), this::addCurrent);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });
        stage.setScene(scene);
        stage.setTitle(deckName);
        if (owner != null) {
            stage.initOwner(owner);
        }
    }

    public void show() {
        stage.show();
        editor.focusFirst();
    }

    public FlashcardEditor editor() {
        return editor;
    }

    /** Adicionar: an empty flashcard is not added. */
    void addCurrent() {
        Flashcard current = editor.flashcard();
        if (current.front().isBlank() && current.image() == null && current.frontImages().isEmpty()) {
            return;
        }
        add.accept(current);
        FlashcardType type = current.type();
        Flashcard next = new Flashcard();
        next.setType(type);
        next.setInverter(current.inverter());
        editor.edit(next);
        editor.focusFirst();
    }
}

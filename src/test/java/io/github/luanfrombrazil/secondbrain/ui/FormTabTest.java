package io.github.luanfrombrazil.secondbrain.ui;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tab in a form goes from field to field, a text area included (interface.md). */
class FormTabTest {

    @Test
    void tabGoesFromFieldToFieldAndBack() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                TextField name = new TextField("Prova");
                TextArea text = new TextArea();
                DatePicker day = new DatePicker();
                Spinner<Integer> times = new Spinner<>(1, 9, 1);
                times.setEditable(true);
                VBox form = new VBox(name, new Button("Apagar"), text, day, times);
                FormTab.install(form);
                Scene scene = new Scene(form, 400, 400);
                form.applyCss();
                form.layout();
                assertEquals(List.of(name, text, day, times), FormTab.fields(form));
                name.requestFocus();
                tab(scene, false);
                assertSame(text, scene.getFocusOwner(), "the text area does not keep the Tab");
                assertTrue(text.getText().isEmpty());
                tab(scene, false);
                assertTrue(inside(scene.getFocusOwner(), day));
                tab(scene, false);
                assertTrue(inside(scene.getFocusOwner(), times));
                tab(scene, false);
                assertSame(name, scene.getFocusOwner(), "after the last, the first");
                tab(scene, true);
                assertTrue(inside(scene.getFocusOwner(), times), "Shift+Tab goes back");
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static void tab(Scene scene, boolean back) {
        scene.getFocusOwner().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, back, false, false,
                false));
    }

    private static boolean inside(Node node, Node field) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == field) {
                return true;
            }
        }
        return false;
    }
}

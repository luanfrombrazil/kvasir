package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The popup drawn inside the window: its place, what closes it, and the theme of a popup's box. No window opens. */
class ScenePopupTest {

    @Test
    void thePopupSitsInTheSceneAndClosesOnAClickOutsideOrEsc() throws Exception {
        run(() -> {
            Button opener = new Button("Foco");
            opener.relocate(10, 250);
            Pane root = new Pane(opener);
            Scene scene = new Scene(root, 400, 300);
            Pane box = new StackPane();
            box.setPrefSize(120, 80);
            VBox content = new VBox(box);
            ScenePopup popup = new ScenePopup(content);

            popup.show(opener, 60, 280, false);
            assertTrue(popup.isShowing());
            assertTrue(root.getChildren().contains(content.getParent()));
            assertEquals(60, content.getParent().getLayoutX(), 0.1);
            assertEquals(200, content.getParent().getLayoutY(), 0.1);

            Event.fireEvent(box, press());
            assertTrue(popup.isShowing(), "a click inside keeps it open");
            Event.fireEvent(root, press());
            assertFalse(popup.isShowing());
            assertFalse(root.getChildren().contains(content.getParent()));

            popup.show(opener, 390, 280, false);
            assertEquals(400 - 120 - 4, content.getParent().getLayoutX(), 0.1, "it moves in to stay inside");
            Event.fireEvent(root, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertFalse(popup.isShowing());

            popup.show(opener, 60, 280, false);
            MouseEvent onOpener = press();
            Event.fireEvent(opener, onOpener);
            assertFalse(popup.isShowing(), "a press on its button only closes it");
            assertTrue(scene.getRoot() == root);
        });
    }

    @Test
    void aPopupBoxWithTheRootClassTakesTheTheme() throws Exception {
        run(() -> {
            Pane box = new Pane();
            box.getStyleClass().add("root");
            Scene scene = new Scene(new Pane(box), 100, 100);
            Themes.Theme was = Themes.theme();
            boolean contrast = Themes.contrast();
            try {
                Themes.use(Themes.Theme.LIGHT, false);
                Themes.apply(scene);
                assertTrue(box.getStyleClass().contains(Themes.Theme.LIGHT.id));
                Themes.use(Themes.Theme.DARK, false);
                Themes.apply(scene);
                assertFalse(box.getStyleClass().contains(Themes.Theme.LIGHT.id));
                assertTrue(box.getStyleClass().contains(Themes.Theme.DARK.id));
            } finally {
                Themes.use(was, contrast);
            }
        });
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null);
    }

    private static void run(Runnable test) throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                test.run();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }
}

package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.stage.Popup;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * One menu open at a time, closed by a click elsewhere, a scroll or Esc; a press on the button
 * that opened it only closes it. Only runs with: mvn test -Dcapture=true -Dtest=PopupGuardTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class PopupGuardTest {

    @Test
    void menusCloseAsOne() throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                Pane area = new Pane();
                area.setPrefSize(600, 400);
                int[] opened = {0};
                Button opener = new Button("Abrir");
                ContextMenu fromButton = new ContextMenu(new MenuItem("b"));
                opener.setOnAction(e -> {
                    opened[0]++;
                    fromButton.show(opener, javafx.geometry.Side.BOTTOM, 0, 0);
                });
                StackPane root = new StackPane(area, opener);
                Scene scene = new Scene(root, 600, 400);
                PopupGuard.install(scene);
                Stage stage = new Stage();
                stage.setScene(scene);
                stage.show();

                ContextMenu first = new ContextMenu(new MenuItem("a"));
                first.show(area, stage.getX() + 50, stage.getY() + 50);
                Popup second = new Popup();
                second.getContent().add(new Button("x"));
                second.show(area, stage.getX() + 80, stage.getY() + 80);
                Platform.runLater(() -> {
                try {
                check(!first.isShowing(), "Opening a menu leaves the other open");

                press(area);
                check(!second.isShowing(), "A click elsewhere leaves the menu open");

                first.show(area, stage.getX() + 50, stage.getY() + 50);
                Event.fireEvent(area, new ScrollEvent(ScrollEvent.SCROLL, 5, 5, 5, 5, false, false, false, false,
                        false, false, 0, -40, 0, -40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                        ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
                check(!first.isShowing(), "A scroll leaves the menu open");

                first.show(area, stage.getX() + 50, stage.getY() + 50);
                Event.fireEvent(area, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                        false, false, false, false));
                check(!first.isShowing(), "Esc leaves the menu open");

                opener.fire();
                check(fromButton.isShowing() && opened[0] == 1, "The button does not open its menu");
                press(opener);
                check(!fromButton.isShowing(), "A press on the opener leaves its menu open");
                stage.close();
                done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
                });
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static void press(javafx.scene.Node target) {
        MouseEvent event = new MouseEvent(MouseEvent.MOUSE_PRESSED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, true, null);
        Event.fireEvent(target, event);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}

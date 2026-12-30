package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A dark page in a light app makes the window go to the dark theme slowly, and only then. Without a window. */
class ThemeFadeTest {

    @Test
    void aPageOfAnotherBrightnessFadesTheWindowAndATheSameOneDoesNot() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Scene[] scene = new Scene[1];
        on(() -> {
            Themes.use(Themes.Theme.LIGHT, false);
            scene[0] = new Scene(new Pane(), 100, 100);
            Themes.apply(scene[0]);
            Themes.showPage(scene[0], Themes.Theme.SEPIA);
        });
        Thread.sleep(300);
        assertEquals("", style(scene[0]), "a light page in a light app changes at once");
        on(() -> Themes.showPage(scene[0], Themes.Theme.DARK));
        Thread.sleep(500);
        String middle = style(scene[0]);
        assertTrue(middle.contains("/*fade*/") && middle.contains("-sb-app"), middle);
        assertTrue(scene[0].getRoot().getStyleClass().contains("dark"));
        Thread.sleep(1600);
        assertEquals("", style(scene[0]), "the fade gives the style back at its end");
        on(() -> Themes.use(Themes.Theme.DARK, false));
    }

    private static String style(Scene scene) throws Exception {
        CompletableFuture<String> seen = new CompletableFuture<>();
        Platform.runLater(() -> seen.complete(scene.getRoot().getStyle()));
        return seen.get(10, TimeUnit.SECONDS);
    }

    private static void on(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(10, TimeUnit.SECONDS);
    }
}

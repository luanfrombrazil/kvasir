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
            if (Themes.showPage(scene[0], Themes.Theme.SEPIA) != null) {
                throw new AssertionError("no fade between two light themes");
            }
        });
        Thread.sleep(300);
        assertEquals("", style(scene[0]), "a light page in a light app changes at once");
        on(() -> {
            // The page is told the color the window had, to come in over it.
            if (!Palette.parse(Palette.stylesheet(), Themes.classes(Themes.Theme.SEPIA, false)).get("-sb-app")
                    .equals(Themes.showPage(scene[0], Themes.Theme.DARK))) {
                throw new AssertionError("the page is not told the sepia background");
            }
        });
        Thread.sleep(500);
        String middle = style(scene[0]);
        assertTrue(middle.contains("/*fade*/") && middle.contains("-sb-app"), middle);
        assertTrue(scene[0].getRoot().getStyleClass().contains("dark"));
        Thread.sleep(1600);
        assertEquals("", style(scene[0]), "the fade gives the style back at its end");
        // Turned off in Aparência: at once.
        Themes.setFade(false, 3);
        try {
            on(() -> {
                if (Themes.showPage(scene[0], Themes.Theme.LIGHT) != null) {
                    throw new AssertionError("the fade was turned off");
                }
            });
            assertEquals("", style(scene[0]));
            Themes.setFade(true, 9);
            assertEquals(Themes.FADE_MOST, Themes.fadeSeconds());
            Themes.setFade(true, 0);
            assertEquals(Themes.FADE_LEAST, Themes.fadeSeconds());
        } finally {
            Themes.setFade(true, Themes.FADE_SECONDS);
        }
        on(() -> Themes.use(Themes.Theme.DARK, false));
    }

    @Test
    void aBookFollowingTheAppsThemeChangesAtOnce() throws Exception {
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
            // The app went dark with a book on the App page: no slow change, unlike opening a book.
            Themes.showPageAtOnce(scene[0], Themes.Theme.DARK);
        });
        assertEquals("", style(scene[0]), "the change of theme faded");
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

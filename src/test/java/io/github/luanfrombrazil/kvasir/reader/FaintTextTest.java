package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import javafx.application.Platform;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The number of the page and the other faint text of a book are read on every theme. */
class FaintTextTest {

    @Test
    void theFaintTextIsReadOnEveryPageOfEveryTheme() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            Themes.Theme was = Themes.theme();
            boolean contrast = Themes.contrast();
            try {
                for (Themes.Theme app : Themes.Theme.values()) {
                    if (app == Themes.Theme.CUSTOM) {
                        continue;
                    }
                    Themes.use(app, false);
                    for (ReaderSettings.Theme page : ReaderSettings.Theme.values()) {
                        Color paper = page.paper();
                        double faint = Palette.contrast(page.faint(), paper);
                        double full = Palette.contrast(page.ink(), paper);
                        String where = app.id + ", " + page.label + ": " + String.format("%.2f", faint);
                        assertTrue(faint >= Math.min(4, full) - 1e-9, "too faint on " + where);
                        assertTrue(faint < full || full < 4, "not faint on " + where);
                    }
                }
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            } finally {
                Themes.use(was, contrast);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }
}

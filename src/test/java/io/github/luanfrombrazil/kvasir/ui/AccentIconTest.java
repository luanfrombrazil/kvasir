package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** On a button of the accent color, the icon has the color of the button's text, in every theme. No window opens. */
class AccentIconTest {

    @Test
    void theIconOfAnAccentButtonHasTheColorOfItsText() throws Exception {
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
                Button sync = new Button("Sincronizar tudo", Icons.icon("sync", 14));
                sync.getStyleClass().add("primary-button");
                Scene scene = new Scene(new StackPane(sync), 300, 100);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                for (Themes.Theme theme : Themes.Theme.values()) {
                    if (theme == Themes.Theme.CUSTOM) {
                        continue;
                    }
                    Themes.use(theme, false);
                    Themes.apply(scene);
                    scene.getRoot().applyCss();
                    Paint text = ((javafx.scene.text.Text) sync.lookup(".text")).getFill();
                    SVGPath line = (SVGPath) sync.lookup("SVGPath");
                    assertEquals(text, line.getStroke(), theme.id);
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

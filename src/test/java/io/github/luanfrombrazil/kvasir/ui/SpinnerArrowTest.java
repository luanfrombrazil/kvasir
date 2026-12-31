package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Spinner;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The arrows of the number fields of Configurações stand out from their buttons on every theme. */
class SpinnerArrowTest {

    @Test
    void theArrowsOfANumberAreSeenOnEveryTheme() throws Exception {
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
                Spinner<Integer> number = new Spinner<>(1, 10, 5);
                Scene scene = new Scene(new StackPane(number), 300, 100);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                for (Themes.Theme theme : Themes.Theme.values()) {
                    if (theme == Themes.Theme.CUSTOM) {
                        continue;
                    }
                    Themes.use(theme, false);
                    Themes.apply(scene);
                    scene.getRoot().applyCss();
                    for (String arrow : new String[]{"increment", "decrement"}) {
                        Region button = (Region) number.lookup("." + arrow + "-arrow-button");
                        // As the button is at rest, under the mouse and pressed: Modena's rules for those
                        // give it these colors.
                        for (String look : new String[]{"", "-fx-color: -fx-hover-base;", "-fx-color: -fx-pressed-base;"}) {
                            button.setStyle(look);
                            scene.getRoot().applyCss();
                            Color mark = last((Region) number.lookup("." + arrow + "-arrow"));
                            double seen = Palette.contrast(mark, last(button));
                            assertTrue(seen >= 3, theme.id + ", " + arrow + " " + look + ": " + String.format("%.2f", seen));
                        }
                        button.setStyle("");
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

    /** The color painted on top: the last of the backgrounds; of a gradient, the color in its middle. */
    private static Color last(Region region) {
        var fills = region.getBackground().getFills();
        Paint top = fills.get(fills.size() - 1).getFill();
        if (top instanceof LinearGradient gradient) {
            return gradient.getStops().getFirst().getColor().interpolate(gradient.getStops().getLast().getColor(), 0.5);
        }
        return (Color) top;
    }
}

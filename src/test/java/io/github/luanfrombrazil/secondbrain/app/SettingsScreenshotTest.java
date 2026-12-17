package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.CardShape;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.scene.image.WritableImage;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Only runs with: mvn test -Dcapture=true -Dtest=SettingsScreenshotTest */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class SettingsScreenshotTest {

    @TempDir
    Path root;

    @Test
    void everyCategoryOfTheSettingsOpens() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            LevelEditor setup = new LevelEditor(vault, track);
            CompletableFuture<Void> done = new CompletableFuture<>();
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("secondbrain.css").toExternalForm());
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setScene(scene);
                    stage.show();
                    java.util.List<String> left = new java.util.ArrayList<>(SettingsWindow.CATEGORIES);
                    Runnable[] next = new Runnable[1];
                    next[0] = () -> {
                        try {
                            if (left.isEmpty()) {
                                done.complete(null);
                                return;
                            }
                            String category = left.removeFirst();
                            view.openSettings(category, track);
                            Scene settings = view.settingsWindow().scene();
                            javafx.scene.control.Label title = (javafx.scene.control.Label) settings.getRoot().lookup(".settings-title");
                            if (!category.equals(title.getText())) {
                                throw new AssertionError(category + " shows " + title.getText());
                            }
                            // The picture is taken once a pulse has drawn the page: a runLater alone may
                            // come before it, and the picture then shows the page before.
                            settings.getRoot().applyCss();
                            settings.getRoot().layout();
                            javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(
                                    javafx.util.Duration.millis(80));
                            wait.setOnFinished(f -> {
                                try {
                                    String name = "settings-" + category.toLowerCase(java.util.Locale.ROOT)
                                            .replaceAll("[^a-z]+", "-") + ".png";
                                    write(settings.snapshot(null), folder.resolve(name));
                                    next[0].run();
                                } catch (Throwable e) {
                                    done.completeExceptionally(e);
                                }
                            });
                            wait.play();
                        } catch (Throwable e) {
                            done.completeExceptionally(e);
                        }
                    };
                    next[0].run();
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static void write(WritableImage image, Path file) throws java.io.IOException {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}

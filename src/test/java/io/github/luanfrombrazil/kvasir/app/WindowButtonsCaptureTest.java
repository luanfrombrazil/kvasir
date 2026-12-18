package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.WindowFrame;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The window buttons in a real window, normal and maximized, saved to target/captures.
 * Only runs with: mvn test -Dcapture=true -Dtest=WindowButtonsCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class WindowButtonsCaptureTest {

    @TempDir
    Path root;

    @Test
    void maximizeTurnsIntoRestoreAndBack() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            new LevelEditor(vault, track).createCard("Cálculo I", null);
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.startup(() -> {
                try {
                    Stage stage = new Stage(StageStyle.UNDECORATED);
                    MainView view = new MainView(vault);
                    view.getStyleClass().add("app-frame");
                    Scene scene = new Scene(view, 1280, 760);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    stage.setScene(scene);
                    stage.setX(80);
                    stage.setY(80);
                    stage.show();
                    Button maximize = (Button) view.lookupAll(".window-button").stream().skip(1).findFirst().orElseThrow();
                    assertEquals("Maximizar", maximize.getTooltip().getText());
                    capture(scene, folder, "window-normal");

                    WindowFrame.toggleMaximize(stage);
                    view.applyCss();
                    view.layout();
                    assertTrue(WindowFrame.isMaximized(stage));
                    assertEquals("Restaurar", maximize.getTooltip().getText());
                    capture(scene, folder, "window-maximized");

                    WindowFrame.toggleMaximize(stage);
                    assertFalse(WindowFrame.isMaximized(stage));
                    assertEquals("Maximizar", maximize.getTooltip().getText());
                    stage.close();
                    view.close();
                    done.complete(null);
                } catch (Throwable t) {
                    done.completeExceptionally(t);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    /**
     * The whole window, its top right corner (zoomed four times, to compare the lines pixel by
     * pixel) and its top left (the tabs), at the screen's scale, as the screen shows them.
     * The lines of minimize, maximize and restore must be sharp: no pixel half lit.
     */
    private static void capture(Scene scene, Path folder, String name) throws java.io.IOException {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        double s = scene.getWindow().getRenderScaleX();
        javafx.scene.SnapshotParameters parameters = new javafx.scene.SnapshotParameters();
        parameters.setTransform(new javafx.scene.transform.Scale(s, s));
        WritableImage image = scene.getRoot().snapshot(parameters, null);
        BufferedImage full = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < full.getHeight(); y++) {
            for (int x = 0; x < full.getWidth(); x++) {
                full.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        String suffix = "-" + Math.round(s * 100);
        ImageIO.write(full, "png", folder.resolve(name + suffix + ".png").toFile());
        int width = full.getWidth();
        int corner = (int) Math.round(170 * s);
        write(full.getSubimage(width - corner, 0, corner, (int) Math.round(48 * s)), 4,
                folder.resolve(name + suffix + "-top-right.png"));
        write(full.getSubimage(0, 0, Math.min((int) Math.round(640 * s), width), (int) Math.round(48 * s)), 2,
                folder.resolve(name + suffix + "-top-left.png"));
        for (javafx.scene.Node button : scene.getRoot().lookupAll(".window-button")) {
            Button b = (Button) button;
            if (b.getStyleClass().contains("window-close")) {
                continue;
            }
            javafx.geometry.Bounds box = b.getGraphic().localToScene(b.getGraphic().getBoundsInLocal());
            int x0 = (int) Math.floor(box.getMinX() * s) - 1;
            int y0 = (int) Math.floor(box.getMinY() * s) - 1;
            int x1 = (int) Math.ceil(box.getMaxX() * s) + 1;
            int y1 = (int) Math.ceil(box.getMaxY() * s) + 1;
            int background = luminance(full.getRGB(x0 - 3, y0));
            int strongest = 0;
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    strongest = Math.max(strongest, Math.abs(luminance(full.getRGB(x, y)) - background));
                }
            }
            int half = 0;
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    int d = Math.abs(luminance(full.getRGB(x, y)) - background);
                    if (d > strongest * 0.25 && d < strongest * 0.75) {
                        half++;
                    }
                }
            }
            assertEquals(0, half, b.getTooltip().getText() + " has blurred pixels at " + suffix);
        }
    }

    private static int luminance(int argb) {
        return (((argb >> 16) & 0xff) + ((argb >> 8) & 0xff) + (argb & 0xff)) / 3;
    }

    private static void write(BufferedImage part, int zoom, Path file) throws java.io.IOException {
        BufferedImage zoomed = new BufferedImage(part.getWidth() * zoom, part.getHeight() * zoom, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = zoomed.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(part, 0, 0, zoomed.getWidth(), zoomed.getHeight(), null);
        g.dispose();
        ImageIO.write(zoomed, "png", file.toFile());
    }
}

package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.lab.Samples;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shapes of the cards (D-82) at each zoom. Only runs with: mvn test -Dcapture=true -Dtest=ShapesScreenshotTest */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ShapesScreenshotTest {

    private static final int WIDTH = 1300;
    private static final int HEIGHT = 820;

    @Test
    void capture() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        CountDownLatch end = new CountDownLatch(1);
        Throwable[] failure = new Throwable[1];
        Platform.startup(() -> {
            try {
                Fonts.load();
                capture(folder, 1.0, "shapes-near");
                capture(folder, 0.7, "shapes-medium");
                capture(folder, 0.45, "shapes-far");
                capture(folder, 0.1, "shapes-dots");
            } catch (Throwable e) {
                failure[0] = e;
            } finally {
                end.countDown();
            }
        });
        assertTrue(end.await(120, TimeUnit.SECONDS));
        if (failure[0] != null) {
            throw new AssertionError(failure[0]);
        }
    }

    private void capture(Path folder, double zoom, String name) throws IOException {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Samples.Sample sample = Samples.shapes();
        view.show(sample.graph(), sample.cards(), sample.pointNotes());
        view.settle();
        view.frameImmediately();
        view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, zoom / view.camera().scale());
        view.camera().centerOn(0, 80, WIDTH, HEIGHT);
        view.camera().jumpToTarget();
        view.settle();
        view.drawNow();
        WritableImage image = view.canvas().snapshot(null, null);
        ImageIO.write(toBuffered(image), "png", folder.resolve(name + ".png").toFile());
    }

    private static BufferedImage toBuffered(WritableImage image) {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        return output;
    }
}

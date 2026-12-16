package io.github.luanfrombrazil.secondbrain.note;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unificar LaTeX decides the document; the type only counts with it on. */
class ComposePanelTest {

    @Test
    void theTypeCountsOnlyWhenTheLatexIsUnified() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ComposePanel panel = new ComposePanel(new ComposePanel.Host() {
                    public void reordered(List<String> ids) {
                    }

                    public void generate() {
                    }

                    public void close() {
                    }
                });
                panel.setTitle("Geometria Analítica");
                panel.show(List.of(new ComposePanel.Item("1", "Vetores"), new ComposePanel.Item("2", "Bases")));
                panel.setDocumentClass("book");
                assertEquals(new ComposedDocument.Options("book", true), panel.options());
                StackPane root = new StackPane(panel);
                root.setStyle("-fx-padding: 20");
                Scene scene = new Scene(root, 380, 420);
                scene.getStylesheets().add(getClass().getResource("/io/github/luanfrombrazil/secondbrain/app/secondbrain.css").toExternalForm());
                if (Boolean.getBoolean("capture")) {
                    root.applyCss();
                    root.layout();
                    write(scene.snapshot(null), Path.of("target/captures/compor.png"));
                }
                panel.setUnified(false);
                assertEquals(new ComposedDocument.Options(null, false), panel.options());
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static void write(WritableImage image, Path file) throws Exception {
        Files.createDirectories(file.getParent());
        BufferedImage output = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < output.getHeight(); y++) {
            for (int x = 0; x < output.getWidth(); x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}

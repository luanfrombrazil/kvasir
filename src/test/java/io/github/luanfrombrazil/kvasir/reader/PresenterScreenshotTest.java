package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import javafx.scene.Scene;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationText;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Only runs with: mvn test -Dcapture=true -Dtest=PresenterScreenshotTest */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class PresenterScreenshotTest {

    @TempDir
    Path root;

    @Test
    void slidesShowTheNextOneAndTheNotes() throws Exception {
        Path slides = root.resolve("aula.pdf");
        try (PDDocument document = new PDDocument()) {
            java.awt.Color[] colors = {new java.awt.Color(40, 90, 160), new java.awt.Color(196, 120, 30),
                    new java.awt.Color(60, 140, 90)};
            for (java.awt.Color color : colors) {
                PDPage page = new PDPage(new PDRectangle(960, 540));
                document.addPage(page);
                try (var content = new PDPageContentStream(document, page)) {
                    content.setNonStrokingColor(color);
                    content.addRect(60, 60, 840, 420);
                    content.fill();
                }
            }
            PDAnnotationText note = new PDAnnotationText();
            note.setContents("Lembrar de mostrar o exemplo da regra da cadeia antes da prova.");
            note.setRectangle(new PDRectangle(20, 20, 20, 20));
            document.getPage(0).getAnnotations().add(note);
            document.save(slides.toFile());
        }
        Path folder = Files.createDirectories(Path.of("target", "captures"));
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                ReaderView reader = ReaderView.open(slides, "Aula 7", ReaderSettings.DEFAULT, 0, 0, new ReaderView.Host() {
                    @Override
                    public void back() {
                    }

                    @Override
                    public void moved(int chapter, double fraction, int page, int pages, double progress) {
                    }

                    @Override
                    public void settingsChanged(ReaderSettings settings) {
                    }

                    @Override
                    public void theater(boolean on) {
                    }
                });
                Scene scene = new Scene(reader, 1400, 820);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                var pages = reader.pagesForTest();
                if (!pages.canPresent()) {
                    throw new AssertionError("Wide pages were not taken as slides");
                }
                pages.setPresenting(true);
                reader.applyCss();
                reader.layout();
                pages.setPresenting(true);
                javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(2));
                wait.setOnFinished(e -> {
                    try {
                        reader.applyCss();
                        reader.layout();
                        var image = scene.snapshot(null);
                        int w = (int) image.getWidth();
                        int h = (int) image.getHeight();
                        var output = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                        for (int y = 0; y < h; y++) {
                            for (int x = 0; x < w; x++) {
                                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                            }
                        }
                        ImageIO.write(output, "png", folder.resolve("reader-presenter.png").toFile());
                        done.complete(null);
                    } catch (Exception failure) {
                        done.completeExceptionally(failure);
                    }
                });
                wait.play();
            } catch (Throwable failure) {
                done.completeExceptionally(failure);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}

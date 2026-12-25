package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.VideosProperty;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.video.VideoSource;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * A pasted YouTube link learns its title, channel, date and thumbnail, and shows in the card
 * editor and in the open card of the graph. Only runs with:
 * mvn test -Dcapture=true -Dtest=VideosCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class VideosCaptureTest {

    @TempDir
    Path root;

    @Test
    void theLinkLearnsItsDataAndShows() throws Exception {
        Path folder = Path.of("target", "screenshots");
        Files.createDirectories(folder);
        byte[] thumbnail = thumbnail();
        MediaController.useVideoSource(new VideoSource() {
            @Override
            public Info fetch(String url) {
                return url.contains("aaaaaaaaaaa")
                        ? new Info("Regra da cadeia, explicada", "Canal de Matemática", LocalDate.of(2021, 3, 12),
                        "https://i.ytimg.com/vi/aaaaaaaaaaa/hqdefault.jpg")
                        : new Info("Derivada implícita em 10 minutos", "Aulas de Cálculo", LocalDate.of(2019, 8, 30),
                        "https://i.ytimg.com/vi/bbbbbbbbbbb/hqdefault.jpg");
            }

            @Override
            public byte[] download(String url) {
                return thumbnail;
            }
        });
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card derivatives = setup.createCard("Derivadas", null);
            setup.createCard("Integrais", null);
            setup.add(derivatives, io.github.luanfrombrazil.kvasir.property.PropertyKind.VIDEOS, p -> p.add("https://www.youtube.com/watch?v=aaaaaaaaaaa"));
            setup.add(derivatives, io.github.luanfrombrazil.kvasir.property.PropertyKind.VIDEOS, p -> p.add("https://youtu.be/bbbbbbbbbbb"));

            CompletableFuture<Void> done = new CompletableFuture<>();
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1400, 860);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setScene(scene);
                    stage.show();
                    view.showView("graph");
                    waitFor(() -> learned(vault, derivatives.id()), () -> {
                        try {
                            view.openCard(derivatives.id());
                            view.applyCss();
                            view.layout();
                            if (view.lookupAll(".video-row").size() != 2) {
                                throw new AssertionError("The editor does not list the two videos");
                            }
                            var graph = view.graphView();
                            graph.settle();
                            graph.focusCard(derivatives.id());
                            graph.showExpanded(derivatives.id());
                            graph.drawNow();
                            graph.settle();
                            graph.drawNow();
                            waitFor(() -> true, () -> {
                                try {
                                    graph.drawNow();
                                    write(scene.snapshot(null), folder.resolve("videos.png"));
                                    stage.close();
                                    done.complete(null);
                                } catch (Throwable e) {
                                    done.completeExceptionally(e);
                                }
                            }, done, 30);
                        } catch (Throwable e) {
                            done.completeExceptionally(e);
                        }
                    }, done, 0);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
        try (Vault reopened = Vault.open(root)) {
            Card saved = reopened.tracks().getFirst().cards().stream()
                    .filter(c -> "Derivadas".equals(c.title())).findFirst().orElseThrow();
            var videos = saved.property(VideosProperty.class).orElseThrow().videos();
            if (!"Canal de Matemática".equals(videos.getFirst().channel())
                    || !"2019-08-30".equals(videos.get(1).published())) {
                throw new AssertionError("The learned data was not written in the card file: " + videos);
            }
        }
    }

    private static boolean learned(Vault vault, String id) {
        for (Track track : vault.tracks()) {
            for (Card card : track.cards()) {
                if (card.id().equals(id)) {
                    return card.property(VideosProperty.class)
                            .map(v -> v.videos().stream().allMatch(VideosProperty.Video::known)).orElse(false);
                }
            }
        }
        return false;
    }

    /** Runs then once ready holds, after at least the given frames; fails after ten seconds. */
    private static void waitFor(BooleanSupplier ready, Runnable then, CompletableFuture<Void> done, int frames) {
        new AnimationTimer() {
            private long start;
            private int seen;

            @Override
            public void handle(long now) {
                if (start == 0) {
                    start = now;
                }
                seen++;
                if (seen >= frames && ready.getAsBoolean()) {
                    stop();
                    then.run();
                } else if (now - start > 10_000_000_000L) {
                    stop();
                    done.completeExceptionally(new AssertionError("Timed out waiting"));
                }
            }
        }.start();
    }

    private static byte[] thumbnail() throws IOException {
        BufferedImage image = new BufferedImage(480, 360, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(0x3a6ea5), 480, 360, new Color(0xc94f4f)));
        g.fillRect(0, 0, 480, 360);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", bytes);
        return bytes.toByteArray();
    }

    private static void write(WritableImage image, Path file) throws IOException {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}

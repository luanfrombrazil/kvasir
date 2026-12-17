package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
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

/**
 * A suggestion taken: up close, the new card is joined to the one that suggested it by one dashed
 * line, with no chip of it around the card. Only runs with:
 * mvn test -Dcapture=true -Dtest=SuggestionLinkCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class SuggestionLinkCaptureTest {

    @TempDir
    Path root;

    @Test
    void theTakenSuggestionIsALineNotAChip() throws Exception {
        Path folder = Files.createDirectories(Path.of("target", "captures"));
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Matemática");
            LevelEditor setup = new LevelEditor(vault, track);
            Card module = setup.createCard("Matemática Discreta", null);
            Files.writeString(vault.notePath(module), Files.readString(vault.notePath(module))
                    .replace("\\end{document}", "\\section{Ementa}\n\\section{Bibliografia}\n\\end{document}"));
            Card ementa = setup.createFromSuggestion(module, "Ementa");
            CompletableFuture<Void> finished = new CompletableFuture<>();
            Runnable run = () -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("secondbrain.css").toExternalForm());
                    view.openTrack(track);
                    view.showView("graph");
                    view.applyCss();
                    view.layout();
                    var graph = TrackGraphBridge.build(track, track.cards(), c -> "").graph();
                    assertEquals(1, graph.links().size(), "the link of both cards is one line");
                    view.graphView().settle();
                    view.graphView().camera().zoomAtCursor(600, 400, 1 / view.graphView().camera().scale());
                    view.graphView().focusCard(module.id());
                    view.graphView().settle();
                    view.graphView().drawNow();
                    write(scene.snapshot(null), folder.resolve("suggestion-link.png"));
                    finished.complete(null);
                } catch (Throwable e) {
                    finished.completeExceptionally(e);
                }
            };
            try {
                Platform.startup(run);
            } catch (IllegalStateException alreadyStarted) {
                Platform.runLater(run);
            }
            finished.get(60, TimeUnit.SECONDS);
            assertEquals(2, track.cards().size(), ementa.title());
        }
    }

    private static void write(WritableImage image, Path file) throws java.io.IOException {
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

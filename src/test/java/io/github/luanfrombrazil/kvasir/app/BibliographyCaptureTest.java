package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * The card's bibliography: works of the Biblioteca listed in the editor and in the open card, a
 * missing one as a ghost, the search field adding one, the card's works first in Inserir citação,
 * and a click opening the reader. Only runs with: mvn test -Dcapture=true -Dtest=BibliographyCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class BibliographyCaptureTest {

    @TempDir
    Path root;

    @Test
    void theWorksShowAndOpen() throws Exception {
        Path folder = Path.of("target", "screenshots");
        Files.createDirectories(folder);
        Path library = Files.createDirectories(root.resolve("Biblioteca"));
        ShelfScreenshotTest.pdf(library.resolve("Calculo/stewart-calculo-vol1.pdf"), "Cálculo, vol. 1", "James Stewart", 4, null);
        ShelfScreenshotTest.pdf(library.resolve("Calculo/strang-algebra.pdf"), "Álgebra Linear e suas Aplicações", "Gilbert Strang", 3, null);
        ShelfScreenshotTest.pdf(library.resolve("Calculo/apostol.pdf"), "Calculus", "Tom Apostol", 3, null);
        try (Vault vault = Vault.open(root.resolve("Acervo"))) {
            vault.saveSettings(Map.of(Vault.EXTERNAL_LIBRARY, library.toString()));
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card derivatives = setup.createCard("Derivadas", null);
            setup.createCard("Integrais", null);
            setup.add(derivatives, io.github.luanfrombrazil.kvasir.property.PropertyKind.BIBLIOGRAPHY, p -> p.add(new Work("Calculo/stewart-calculo-vol1.pdf", "Cálculo, vol. 1", "James Stewart", true)));
            setup.add(derivatives, io.github.luanfrombrazil.kvasir.property.PropertyKind.BIBLIOGRAPHY, p -> p.add(new Work("Calculo/guidorizzi.pdf", "Um Curso de Cálculo", "Hamilton Guidorizzi", false)));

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
                    waitFor(() -> !view.library.libraryBusy() && view.notes.libraryWorks().size() == 3, () -> {
                        view.openCard(derivatives.id());
                        view.applyCss();
                        view.layout();
                        check(view.lookupAll(".work-row").size() == 2, "The editor does not list the two works");
                        check(view.lookupAll(".work-ghost").size() == 1, "The missing work is not a ghost");
                        // The field searches the Biblioteca; Enter adds the first match.
                        TextField field = (TextField) view.lookupAll(".add-field").stream()
                                .filter(n -> "Adicionar da Biblioteca".equals(((TextField) n).getPromptText()))
                                .findFirst().orElseThrow();
                        field.requestFocus();
                        field.setText("strang");
                        field.fireEvent(new javafx.event.ActionEvent());
                        var works = derivatives.property(BibliographyProperty.class).orElseThrow().works();
                        check(works.size() == 3 && works.get(2).key().equals("Calculo/strang-algebra.pdf"),
                                "The search did not add Strang: " + works);
                        // Inserir citação: the card's works first, the rest of the Biblioteca after.
                        var citations = view.notes.citations(derivatives);
                        check(citations.size() == 3 && citations.get(0).linked() && citations.get(1).linked()
                                        && !citations.get(2).linked() && citations.get(0).key().equals("stewart"),
                                "The card's works do not come first: " + citations);
                        view.applyCss();
                        view.layout();
                        var graph = view.graphView();
                        graph.settle();
                        graph.focusCard(derivatives.id());
                        graph.showExpanded(derivatives.id());
                        graph.drawNow();
                        graph.settle();
                        graph.drawNow();
                        try {
                            write(scene.snapshot(null), folder.resolve("bibliography.png"));
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                        // A click on a work opens it in the reader.
                        Node row = view.lookupAll(".work-row").stream()
                                .filter(n -> !n.getStyleClass().contains("work-ghost")).findFirst().orElseThrow();
                        click(row);
                        check("book".equals(view.centerShows()), "The work did not open in the reader: " + view.centerShows());
                        stage.close();
                        done.complete(null);
                    }, done);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void click(Node node) {
        for (var type : java.util.List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
            Event.fireEvent(node, new MouseEvent(type, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, true, false, true, null));
        }
    }

    /** Runs then once ready holds; fails after fifteen seconds. */
    private static void waitFor(BooleanSupplier ready, Runnable then, CompletableFuture<Void> done) {
        new AnimationTimer() {
            private long start;

            @Override
            public void handle(long now) {
                if (start == 0) {
                    start = now;
                }
                if (ready.getAsBoolean()) {
                    stop();
                    try {
                        then.run();
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    }
                } else if (now - start > 15_000_000_000L) {
                    stop();
                    done.completeExceptionally(new AssertionError("Timed out waiting"));
                }
            }
        }.start();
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

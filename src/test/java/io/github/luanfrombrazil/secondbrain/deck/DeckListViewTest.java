package io.github.luanfrombrazil.secondbrain.deck;

import io.github.luanfrombrazil.secondbrain.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The list of decks (L1) and the covers (L2) of 5.11, without a window. The pictures go to
 * target/captures only with -Dcapture=true.
 */
class DeckListViewTest {

    private static final List<DeckListView.Row> ROWS = List.of(
            new DeckListView.Row("a", "Cálculo · fórmulas", "#3574f0", "Cálculo", 5, 2, 12,
                    List.of("Derivadas", "Integrais", "Limites", "Séries", "Sequências")),
            new DeckListView.Row("b", "Inglês · verbos", "#3a8f5c", "Idiomas", 0, 0, 0, List.of()),
            new DeckListView.Row("c", "Anatomia", "#b07d12", "Medicina", 20, 0, 8, List.of()));

    @Test
    void theListFiltersSearchesAndCreates() throws Exception {
        run(() -> {
            List<String> created = new ArrayList<>();
            List<List<String>> studied = new ArrayList<>();
            DeckListView view = new DeckListView();
            view.setActions(new DeckListView.Actions() {
                @Override
                public void create(String name) {
                    created.add(name);
                }

                @Override
                public void studyAll(List<String> deckIds) {
                    studied.add(deckIds);
                }
            });
            Scene scene = scene(view);
            view.show(ROWS);
            layout(scene);
            assertEquals("3 baralhos", texts(view).stream().filter(t -> t.endsWith("baralhos")).findFirst().orElse(""));
            assertEquals(3, view.lookupAll(".deck-row").size());
            assertTrue(texts(view).contains("em dia"), "a deck with nothing due says so");
            assertTrue(texts(view).contains("+2"), "three chips and the rest counted");
            Button all = (Button) view.lookupAll(".primary-button").stream()
                    .filter(n -> n instanceof Button b && b.getText().startsWith("Estudar tudo")).findFirst().orElseThrow();
            assertEquals("Estudar tudo  47", all.getText());
            all.fire();
            assertEquals(List.of(List.of("a", "c")), studied, "only the decks with something due");
            capture(scene, "decks-list.png");

            view.setFilter(DeckListView.Filter.UP_TO_DATE);
            assertEquals(List.of("b"), view.shown().stream().map(DeckListView.Row::id).toList());
            view.setFilter(DeckListView.Filter.DUE);
            assertEquals(List.of("a", "c"), view.shown().stream().map(DeckListView.Row::id).toList());
            view.setFilter(DeckListView.Filter.ALL);
            view.setTrack("Medicina");
            assertEquals(List.of("c"), view.shown().stream().map(DeckListView.Row::id).toList());
            view.setTrack(null);
            ((TextField) view.lookup(".shelf-search")).setText("integr");
            assertEquals(List.of("a"), view.shown().stream().map(DeckListView.Row::id).toList(),
                    "the search finds a deck by its card too");
            ((TextField) view.lookup(".shelf-search")).setText("");

            view.setCovers(true);
            layout(scene);
            assertEquals(3, view.lookupAll(".deck-cover").size());
            captureNode(view.lookup(".deck-content"), "decks-covers-content.png");
            view.setCovers(false);

            view.startNaming();
            layout(scene);
            TextField name = (TextField) view.lookup(".deck-name-field");
            name.setText("Física");
            name.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                    javafx.scene.input.KeyCode.ENTER, false, false, false, false));
            assertEquals(List.of("Física"), created);
        });
    }

    private static Scene scene(DeckListView view) {
        Fonts.load();
        Scene scene = new Scene(view, 1280, 720);
        scene.getStylesheets().add(DeckListView.class.getResource(
                "/io/github/luanfrombrazil/secondbrain/app/secondbrain.css").toExternalForm());
        return scene;
    }

    private static void layout(Scene scene) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    private static List<String> texts(Node root) {
        return root.lookupAll(".label").stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText()).toList();
    }

    private static void capture(Scene scene, String name) throws Exception {
        if (!Boolean.getBoolean("capture")) {
            return;
        }
        // Without a window there is no pulse: the scroll pane lays its content out on the second pass.
        layout(scene);
        layout(scene);
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        javafx.scene.image.WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", folder.resolve(name).toFile());
    }

    private static void captureNode(Node node, String name) throws Exception {
        if (!Boolean.getBoolean("capture")) {
            return;
        }
        Scene scene = node.getScene();
        layout(scene);
        write(node.snapshot(null, null), name);
    }

    private static void write(javafx.scene.image.WritableImage image, String name) throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", folder.resolve(name).toFile());
    }

    private interface Step {
        void run() throws Exception;
    }

    private static void run(Step step) throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                step.run();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}

package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Control;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fields of a flashcard (E1, E2), without a window. The pictures only with -Dcapture=true. */
class FlashcardEditorTest {

    private static final FlashcardEditor.Pictures PICTURES = new FlashcardEditor.Pictures() {
        @Override
        public String store(Image image) {
            return "pasted.png";
        }

        @Override
        public String choose() {
            return "chosen.png";
        }

        @Override
        public Image load(String path) {
            WritableImage image = new WritableImage(300, 180);
            for (int y = 0; y < 180; y++) {
                for (int x = 0; x < 300; x++) {
                    image.getPixelWriter().setColor(x, y, Color.hsb(x * 1.2, 0.35, 0.45));
                }
            }
            return image;
        }
    };

    @Test
    void tabGoesFromFieldToFieldAndTheTypeKeepsTheText() throws Exception {
        run(() -> {
            AtomicInteger changes = new AtomicInteger();
            FlashcardEditor editor = new FlashcardEditor(PICTURES, changes::incrementAndGet);
            Flashcard flashcard = new Flashcard();
            editor.edit(flashcard);
            Scene scene = scene(editor);
            List<Control> order = editor.order();
            assertEquals(3, order.size(), "Frente, Verso and the Inversor, right below the Verso");
            assertInstanceOf(CheckBox.class, order.get(2));
            ((TextArea) order.get(0)).setText("Capital da França");
            ((TextArea) order.get(1)).setText("Paris");
            order.get(0).requestFocus();
            tab(scene, false);
            assertSame(order.get(1), scene.getFocusOwner(), "Tab goes to the Verso, as in a form");
            tab(scene, false);
            assertSame(order.get(2), scene.getFocusOwner());
            tab(scene, true);
            assertSame(order.get(1), scene.getFocusOwner(), "Shift+Tab goes back");
            assertEquals("Paris", ((TextArea) order.get(1)).getText(), "no tab typed in the field");
            ((CheckBox) order.get(2)).setSelected(true);
            assertEquals(2, editor.lookupAll(".flashcard-preview-card").size(), "the Inversor shows two cards");
            capture(scene, "flashcard-basic.png");

            for (FlashcardType type : FlashcardType.values()) {
                choose(editor, type);
                assertEquals(type, flashcard.type());
                assertEquals("Capital da França", ((TextArea) editor.order().getFirst()).getText(),
                        "the text goes to the first field of " + type.label());
            }
            choose(editor, FlashcardType.TYPE_ANSWER);
            assertEquals("Paris", ((TextArea) editor.order().get(1)).getText(), "the back goes to the Resposta");
            assertTrue(changes.get() > 0);
        });
    }

    @Test
    void theLacunaWrapsTheSelectionAndTheOthersHaveTheirFields() throws Exception {
        run(() -> {
            FlashcardEditor editor = new FlashcardEditor(PICTURES, null);
            Flashcard flashcard = new Flashcard();
            flashcard.setType(FlashcardType.CLOZE);
            flashcard.setFront("A derivada de x² é 2x.");
            editor.edit(flashcard);
            Scene scene = scene(editor);
            TextArea text = (TextArea) editor.order().getFirst();
            text.selectRange(14, 16);
            text.fireEvent(new KeyEvent(KeyEvent.KEY_TYPED, "{", "{", KeyCode.UNDEFINED, false, false, false, false));
            assertEquals("A derivada de {x²} é 2x.", flashcard.front(), "typing { over a selection wraps it");
            assertEquals(List.of("c:x²"), flashcard.keys());
            capture(scene, "flashcard-cloze.png");

            choose(editor, FlashcardType.CHOICE);
            assertEquals(2, editor.lookupAll(".radio-button").size(), "two alternatives to start");
            ((TextField) editor.order().get(1)).setText("Paris");
            ((TextField) editor.order().get(2)).setText("Lyon");
            assertEquals(List.of(new Flashcard.Choice("Paris", true), new Flashcard.Choice("Lyon", false)),
                    flashcard.choices());
            capture(scene, "flashcard-choice.png");

            choose(editor, FlashcardType.OCCLUSION);
            flashcard.setImage("map.png");
            flashcard.regions().add(new Flashcard.Region(0.1, 0.1, 0.3, 0.3, Flashcard.Cover.OUTLINE));
            editor.edit(flashcard);
            layout(scene);
            List<Node> covers = List.copyOf(editor.lookupAll(".flashcard-cover"));
            assertEquals(4, covers.size(), "Contorno, Borrar, Hachurar and Quadricular, stacked");
            Node region = editor.lookup(".flashcard-region");
            region.fireEvent(new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                    javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false, true, false, false,
                    true, false, false, null));
            ((Button) List.copyOf(editor.lookupAll(".flashcard-cover")).get(3)).fire();
            assertEquals(Flashcard.Cover.GRID, flashcard.regions().getFirst().cover(), "the picked region takes the cover");
            assertEquals(List.of("Pergunta", "Resposta"), editor.lookupAll(".flashcard-field-label").stream()
                    .map(n -> ((javafx.scene.control.Label) n).getText()).toList());
            capture(scene, "flashcard-occlusion.png");
        });
    }

    @Test
    void theRegionPickedOnThePictureIsDeletedWithDelete() throws Exception {
        run(() -> {
            FlashcardEditor editor = new FlashcardEditor(PICTURES, null);
            Flashcard flashcard = new Flashcard();
            flashcard.setType(FlashcardType.OCCLUSION);
            flashcard.setImage("map.png");
            flashcard.regions().add(new Flashcard.Region(0.1, 0.1, 0.3, 0.3, Flashcard.Cover.OUTLINE));
            flashcard.regions().add(new Flashcard.Region(0.5, 0.5, 0.3, 0.3, Flashcard.Cover.HATCH));
            editor.edit(flashcard);
            Scene scene = scene(editor);
            Node region = List.copyOf(editor.lookupAll(".flashcard-region")).get(1);
            for (var type : List.of(javafx.scene.input.MouseEvent.MOUSE_PRESSED, javafx.scene.input.MouseEvent.MOUSE_CLICKED)) {
                region.fireEvent(new javafx.scene.input.MouseEvent(type, 0, 0, 0, 0,
                        javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false, true, false, false,
                        true, false, false, null));
            }
            Node focused = scene.getFocusOwner();
            assertSame(editor.lookup(".flashcard-occlusion"), focused, "the picture takes the keys");
            focused.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DELETE, false, false, false, false));
            assertEquals(List.of(Flashcard.Cover.OUTLINE), flashcard.regions().stream().map(Flashcard.Region::cover).toList());
        });
    }

    private static void choose(FlashcardEditor editor, FlashcardType type) {
        editor.lookupAll(".shelf-chip").stream()
                .filter(n -> n instanceof Button b && b.getText().equals(type.label()))
                .map(Button.class::cast).findFirst().orElseThrow().fire();
    }

    private static void tab(Scene scene, boolean back) {
        Node focused = scene.getFocusOwner();
        focused.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, back, false, false, false));
    }

    private static Scene scene(FlashcardEditor editor) {
        Fonts.load();
        StackPane root = new StackPane(editor);
        root.setStyle("-fx-padding: 20; -fx-background-color: #1e1f22;");
        Scene scene = new Scene(root, 520, 640);
        scene.getStylesheets().add(FlashcardEditor.class.getResource(
                "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
        layout(scene);
        return scene;
    }

    private static void layout(Scene scene) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    private static void capture(Scene scene, String name) throws Exception {
        if (!Boolean.getBoolean("capture")) {
            return;
        }
        layout(scene);
        layout(scene);
        WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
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

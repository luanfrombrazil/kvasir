package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.reader.ReaderSettings;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * On screen: with the transition off and the warning on, a light book put on screen in a dark
 * window asks Flashbang! first, under a cover; a change in the Aa panel never asks; and with the
 * transition on, the window goes slowly from one theme to the other. Opens a window. Only runs with:
 * mvn test -Dcapture=true -Dtest=FlashbangScreenTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class FlashbangScreenTest {

    @TempDir
    Path root;

    @Test
    void theWarningAsksOnlyWhenABookComesOnScreen() throws Exception {
        Path library = Files.createDirectories(root.resolve("Biblioteca"));
        for (String name : new String[]{"a.pdf", "b.pdf"}) {
            try (PDDocument document = new PDDocument()) {
                document.addPage(new PDPage());
                document.save(library.resolve(name).toFile());
            }
        }
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Path captures = Files.createDirectories(Path.of("target", "captures"));
        try (Vault vault = Vault.open(Files.createDirectories(root.resolve("acervo")))) {
            vault.saveSettings(Map.of(Vault.EXTERNAL_LIBRARY, library.toString()));
            Stage[] stage = new Stage[1];
            MainView view = on(() -> {
                Themes.use(Themes.Theme.DARK, false);
                Themes.setFade(false, 1.5);
                Themes.setFlashWarning(true);
                MainView made = new MainView(vault);
                stage[0] = new Stage();
                Scene scene = new Scene(made, 1200, 800);
                scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                stage[0].setScene(scene);
                stage[0].show();
                made.showView("shelf");
                made.library.readerSettings = ReaderSettings.DEFAULT.with(ReaderSettings.Theme.LIGHT);
                return made;
            });
            try {
                waitFor(() -> !view.library.libraryBusy());
                // Opened from the shelf: it asks, and the page stays covered meanwhile.
                on(() -> {
                    view.library.openBook("a.pdf");
                    return null;
                });
                Thread.sleep(600);
                assertTrue(dialog().isPresent(), "Flashbang! when a light book opens in a dark window");
                snap(stage[0].getScene(), captures.resolve("flashbang-covered.png"));
                snap(dialog().get().getScene(), captures.resolve("flashbang-dialog.png"));
                press("Abrir");
                Thread.sleep(400);
                assertFalse(dialog().isPresent());
                assertEquals("light", on(() -> view.library.reader("a.pdf").pageTheme()));
                snap(stage[0].getScene(), captures.resolve("flashbang-opened.png"));

                // Another module and back, and the Aa panel to dark and to light again: no question.
                on(() -> {
                    view.showView("graph");
                    view.library.openBook("a.pdf");
                    var reader = view.library.reader("a.pdf");
                    reader.use(reader.settings().with(ReaderSettings.Theme.DARK));
                    reader.use(reader.settings().with(ReaderSettings.Theme.LIGHT));
                    return null;
                });
                Thread.sleep(600);
                assertFalse(dialog().isPresent(), "never for the same book again, nor for the Aa panel");

                // A second light book: Modo Escuro gives its page the app's theme.
                on(() -> {
                    var reader = view.library.reader("a.pdf");
                    reader.use(reader.settings().with(ReaderSettings.Theme.DARK));
                    view.showView("graph");
                    // The Aa panel's choice is for every book: the next one opens light again.
                    view.library.readerSettings = ReaderSettings.DEFAULT.with(ReaderSettings.Theme.LIGHT);
                    view.library.openBook("b.pdf");
                    return null;
                });
                Thread.sleep(600);
                assertTrue(dialog().isPresent(), "Flashbang! for the second book");
                press("Modo Escuro");
                Thread.sleep(400);
                assertEquals(ReaderSettings.Theme.APP, on(() -> view.library.reader("b.pdf").settings().theme()));
                assertTrue(on(() -> Themes.shown(stage[0].getScene()).isDark()), "the window stays dark");

                // Only this book is dark: a later change of size in the Aa panel keeps the light page of every book.
                on(() -> {
                    var reader = view.library.reader("b.pdf");
                    reader.use(reader.settings().withSize(reader.settings().size() + 1));
                    return null;
                });
                assertEquals(ReaderSettings.Theme.LIGHT, on(() -> view.library.readerSettings.theme()),
                        "the Modo Escuro of one book became the theme of every book");
                assertEquals(ReaderSettings.Theme.APP, on(() -> view.library.reader("b.pdf").settings().theme()));

                // The app changes its theme with the book on the App page, the transition on: at once.
                on(() -> {
                    Themes.setFade(true, 1.5);
                    Themes.use(Themes.Theme.LIGHT, false);
                    return null;
                });
                Thread.sleep(300);
                assertEquals("", on(() -> stage[0].getScene().getRoot().getStyle()), "a change of the app's theme faded");
                snap(stage[0].getScene(), captures.resolve("app-theme-at-once.png"));
                on(() -> {
                    Themes.setFade(false, 1.5);
                    Themes.use(Themes.Theme.DARK, false);
                    return null;
                });

                // In the Aa panel, with the transition on: no question, and the window changes slowly.
                on(() -> {
                    Themes.setFade(true, 1.5);
                    var reader = view.library.reader("b.pdf");
                    reader.use(reader.settings().with(ReaderSettings.Theme.LIGHT));
                    return null;
                });
                Thread.sleep(700);
                assertFalse(dialog().isPresent(), "the Aa panel never asks");
                String middle = on(() -> stage[0].getScene().getRoot().getStyle());
                assertTrue(middle.contains("/*fade*/"), "the window is in the middle of the transition");
                snap(stage[0].getScene(), captures.resolve("transition-middle.png"));
                Thread.sleep(1500);
                assertEquals("", on(() -> stage[0].getScene().getRoot().getStyle()));
                snap(stage[0].getScene(), captures.resolve("transition-end.png"));
            } finally {
                on(() -> {
                    for (Window window : java.util.List.copyOf(Window.getWindows())) {
                        if (window instanceof Stage open) {
                            open.close();
                        }
                    }
                    Themes.setFade(true, Themes.FADE_SECONDS);
                    Themes.setFlashWarning(false);
                    Themes.use(Themes.Theme.DARK, false);
                    return null;
                });
            }
        }
    }

    private static Optional<Stage> dialog() throws Exception {
        return on(() -> Window.getWindows().stream().filter(w -> w instanceof Stage s && "Flashbang!".equals(s.getTitle()))
                .map(Stage.class::cast).findFirst());
    }

    private static void press(String text) throws Exception {
        on(() -> {
            Stage stage = dialog().orElseThrow();
            stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                    .filter(b -> text.equals(b.getText())).findFirst().orElseThrow(() -> new AssertionError("no " + text))
                    .fire();
            return null;
        });
    }

    private static void snap(Scene scene, Path file) throws Exception {
        var image = on(() -> scene.snapshot(null));
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        var out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        javax.imageio.ImageIO.write(out, "png", file.toFile());
    }

    private static void waitFor(Callable<Boolean> condition) throws Exception {
        long until = System.currentTimeMillis() + 30_000;
        while (!on(condition)) {
            if (System.currentTimeMillis() > until) {
                throw new AssertionError("timed out");
            }
            Thread.sleep(100);
        }
    }

    private static <T> T on(Callable<T> action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return action.call();
        }
        CompletableFuture<T> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                done.complete(action.call());
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        return done.get(30, TimeUnit.SECONDS);
    }
}

package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Leaving a book read on the whole screen, by changing module or by the ← of the reader, gives the
 * window back with its bars. Only runs with: mvn test -Dcapture=true -Dtest=ReaderFullScreenTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ReaderFullScreenTest {

    @TempDir
    Path root;

    @Test
    void leavingTheBookLeavesTheWholeScreen() throws Exception {
        Path library = Files.createDirectories(root.resolve("Biblioteca"));
        ShelfScreenshotTest.epub(library.resolve("livro.epub"), "Livro", "Autor", "Editora", "2001");
        try (Vault vault = Vault.open(Files.createDirectories(root.resolve("acervo")))) {
            vault.createTrack("Cálculo");
            vault.saveSettings(Map.of(Vault.EXTERNAL_LIBRARY, library.toString()));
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
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    Stage stage = new Stage(javafx.stage.StageStyle.UNDECORATED);
                    stage.setScene(scene);
                    stage.show();
                    javafx.scene.Node bar = view.moduleBar();
                    view.showView("shelf");
                    waitFor(() -> !view.library.libraryBusy(), () -> {
                        view.library.openBook("livro.epub");
                        view.library.toggleReaderFullScreen();
                        check(stage.isFullScreen() && view.getLeft() == null, "The book did not take the whole screen");
                        // Changing module.
                        view.showView("graph");
                        check(!stage.isFullScreen(), "Changing module kept the whole screen");
                        check(hasBar(view, bar), "Changing module left the window without its bar");
                        // The ← of the reader.
                        view.library.openBook("livro.epub");
                        view.library.toggleReaderFullScreen();
                        check(stage.isFullScreen(), "The book did not take the whole screen again");
                        view.library.reader("livro.epub").lookupAll(".button").stream()
                                .filter(b -> b instanceof javafx.scene.control.Button button
                                        && button.getTooltip() != null
                                        && "Voltar à Estante".equals(button.getTooltip().getText()))
                                .findFirst().map(javafx.scene.control.Button.class::cast)
                                .orElseThrow(() -> new AssertionError("No back button")).fire();
                        check(!stage.isFullScreen() && hasBar(view, bar), "The ← kept the whole screen");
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

    private static boolean hasBar(MainView view, javafx.scene.Node bar) {
        return view.getLeft() instanceof javafx.scene.Parent left && left.getChildrenUnmodifiable().contains(bar);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    private static void waitFor(BooleanSupplier ready, Step then, CompletableFuture<Void> done) {
        javafx.animation.AnimationTimer timer = new javafx.animation.AnimationTimer() {
            private final long start = System.nanoTime();

            @Override
            public void handle(long now) {
                if (ready.getAsBoolean()) {
                    stop();
                    try {
                        then.run();
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    }
                } else if (now - start > 10_000_000_000L) {
                    stop();
                    done.completeExceptionally(new AssertionError("Timed out"));
                }
            }
        };
        timer.start();
    }
}

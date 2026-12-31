package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * A PDF opens fitted and turned as it was left, also after the app is opened again. Only runs with:
 * mvn test -Dcapture=true -Dtest=ReaderViewKeptTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ReaderViewKeptTest {

    @TempDir
    Path root;

    @Test
    void thePdfOpensAsItWasLeft() throws Exception {
        Path library = Files.createDirectories(root.resolve("Biblioteca"));
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(library.resolve("aula.pdf").toFile());
        }
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Path folder = Files.createDirectories(root.resolve("acervo"));
        try (Vault vault = Vault.open(folder)) {
            vault.saveSettings(Map.of(Vault.EXTERNAL_LIBRARY, library.toString()));
            read(vault, view -> {
                button(view, "Ajustar à altura").fire();
                button(view, "Girar").fire();
            });
        }
        try (Vault vault = Vault.open(folder)) {
            read(vault, view -> {
                // Fitted to the height, the next fit is the width; turned once, the text layer is on its side.
                button(view, "Ajustar à largura");
                double angle = view.library.reader("aula.pdf").lookup(".pdf-text-layer").getParent().getRotate();
                if (angle != -90) {
                    throw new AssertionError("turned " + angle);
                }
            });
        }
    }

    private static void read(Vault vault, Consumer<MainView> then) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            MainView view;
            try {
                view = new MainView(vault);
            } catch (Exception e) {
                done.completeExceptionally(e);
                return;
            }
            Stage stage = new Stage();
            stage.setScene(new Scene(view, 1200, 800));
            stage.show();
            view.showView("shelf");
            new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (view.library.libraryBusy()) {
                        return;
                    }
                    stop();
                    try {
                        view.library.openBook("aula.pdf");
                        stage.getScene().getRoot().applyCss();
                        stage.getScene().getRoot().layout();
                        then.accept(view);
                        stage.close();
                        done.complete(null);
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    }
                }
            }.start();
        });
        done.get(60, TimeUnit.SECONDS);
    }

    private static Button button(MainView view, String name) {
        return view.library.reader("aula.pdf").lookupAll(".button").stream().filter(b -> name.equals(b.getAccessibleText()))
                .findFirst().map(Button.class::cast).orElseThrow(() -> new AssertionError("no button " + name));
    }
}

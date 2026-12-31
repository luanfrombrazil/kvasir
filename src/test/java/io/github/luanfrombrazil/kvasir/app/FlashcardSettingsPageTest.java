package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Configurações › Flashcards shows its own page: the scheduler, the retention and the limits. */
class FlashcardSettingsPageTest {

    @TempDir
    Path root;

    @Test
    void thePageOfFlashcardsShowsItsSettings() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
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
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setScene(scene);
                    stage.show();
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    // After the pages before it, as when going down the categories.
                    for (String category : SettingsWindow.CATEGORIES) {
                        if (category.equals(SettingsWindow.FLASHCARDS)) {
                            break;
                        }
                        view.openSettings(category, track);
                    }
                    view.openSettings(SettingsWindow.FLASHCARDS, track);
                    Scene settings = view.settingsWindow().scene();
                    settings.getRoot().applyCss();
                    settings.getRoot().layout();
                    assertEquals("Flashcards", ((Label) settings.getRoot().lookup(".settings-title")).getText());
                    assertTrue(settings.getRoot().lookupAll(".label").stream()
                            .anyMatch(n -> n instanceof Label l && "Agendador".equals(l.getText())), "the scheduler");
                    assertEquals(8, settings.getRoot().lookupAll(".spinner").stream()
                            .filter(Spinner.class::isInstance).count(), "retention, limits, day, intervals and leeches");
                    var content = (javafx.scene.control.ScrollPane) settings.getRoot().lookup(".settings-content");
                    assertTrue(content.getContent().lookupAll(".label").stream()
                            .noneMatch(n -> n instanceof Label l && "Trilhas no calendário".equals(l.getText())),
                            "not the calendar page");
                    stage.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }
}

package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** A card changed outside the app (a git pull) is read again; the app's own save is not. No window opens. */
class OutsideChangeTest {

    @TempDir
    Path root;

    @Test
    void aCardChangedOutsideIsReadAgain() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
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
                    new Scene(view, 1200, 800);
                    Path file = root.resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
                    // The app's own save: nothing is read again.
                    view.outside.seen(file);
                    Track before = vault.tracks().getFirst();
                    view.outside.apply();
                    assertEquals(before, vault.tracks().getFirst(), "the app's own write read the track again");
                    // From outside: the track is read again, with the new title.
                    Files.writeString(file, Files.readString(file).replace("Limites", "Limites de fora"));
                    view.outside.seen(file);
                    view.outside.apply();
                    assertEquals("Limites de fora", vault.tracks().getFirst().cards().getFirst().title());
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    void aTrackLeftOutComesInOnceItsFileIsWhole() throws Exception {
        Path file;
        String whole;
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            Track physics = vault.createTrack("Física");
            vault.createCard(physics, null, "Cinemática");
            file = root.resolve(physics.folder()).resolve(".properties/track.yaml");
            whole = Files.readString(file);
        }
        // A sync had written only part of it when the vault opened.
        Files.writeString(file, "");
        try (Vault vault = Vault.open(root)) {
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
                    new Scene(view, 1200, 800);
                    assertEquals(1, vault.tracks().size());
                    Files.writeString(file, whole);
                    view.outside.seen(file);
                    view.outside.apply();
                    assertEquals(2, vault.tracks().size(), "the track whose file is whole now did not come in");
                    assertEquals("Cinemática", vault.tracks().get(1).cards().getFirst().title());
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    void whatGitWritesWhileTheAppWorksIsReadOnceItEnds() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            Path file = root.resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
            String whole = Files.readString(file);
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            MainView[] view = new MainView[1];
            Track[] before = new Track[1];
            onFx(() -> {
                view[0] = new MainView(vault);
                new Scene(view[0], 1200, 800);
                before[0] = vault.tracks().getFirst();
                // A merge half done: the card has conflict marks for a moment.
                view[0].outside.hold();
                Files.writeString(file, "<<<<<<< HEAD\n" + whole + "=======\n" + whole + ">>>>>>> theirs\n");
                view[0].outside.seen(file);
            });
            Thread.sleep(800);
            onFx(() -> assertSame(before[0], vault.tracks().getFirst(), "the track was read in the middle of git's work"));
            onFx(() -> {
                Files.writeString(file, whole.replace("Limites", "Limites juntados"));
                view[0].outside.seen(file);
                view[0].outside.release();
            });
            Thread.sleep(800);
            onFx(() -> {
                assertEquals("Limites juntados", vault.tracks().getFirst().cards().getFirst().title(),
                        "what git wrote was not read once it ended");
                view[0].close();
            });
        }
    }

    private interface FxStep {
        void run() throws Exception;
    }

    private static void onFx(FxStep step) throws Exception {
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

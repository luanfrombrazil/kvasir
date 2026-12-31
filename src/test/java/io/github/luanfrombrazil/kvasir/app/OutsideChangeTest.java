package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void aChangeToAnotherCardKeepsTheNoteTheLevelAndCtrlZ() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card module = vault.createCard(track, null, "Limites");
            Card inner = vault.createCard(track, module, "Laterais");
            Card other = vault.createCard(track, null, "Derivadas");
            Path cards = root.resolve(track.folder()).resolve(".properties/cards");
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            onFx(() -> {
                MainView view = new MainView(vault);
                new Scene(view, 1400, 850);
                view.openCard(inner.id());
                view.home.openCardNote(inner.id());
                Card parent = view.editor.parent();
                Card created = view.editor.createCard("Continuidade", null);
                // A pull changes another card of the same track.
                Path otherFile = cards.resolve(other.id() + ".yaml");
                Files.writeString(otherFile, Files.readString(otherFile).replace("Derivadas", "Derivadas de fora"));
                view.outside.seen(otherFile);
                view.outside.apply();
                assertEquals("Derivadas de fora", vault.tracks().getFirst().cards().stream()
                        .filter(c -> c.id().equals(other.id())).findFirst().orElseThrow().title());
                assertSame(parent, view.editor.parent(), "the level went back to the root");
                assertNotNull(view.noteEditor, "the note of a card that did not change closed");
                assertEquals(inner.id(), view.cardEditor.card().id(), "the editor of a card that did not change closed");
                assertTrue(view.editor.undo(), "Ctrl Z was lost");
                assertFalse(module.innerCards().contains(created), "Ctrl Z did not take the new card away");
                // Now the card of the note changes: its note and its editor close.
                Path innerFile = cards.resolve(inner.id() + ".yaml");
                Files.writeString(innerFile, Files.readString(innerFile).replace("Laterais", "Laterais de fora"));
                view.outside.seen(innerFile);
                view.outside.apply();
                assertNull(view.noteEditor, "the note of the card that changed stayed open");
                assertNull(view.cardEditor, "the editor of the card that changed stayed open");
                assertEquals("Laterais de fora", inner.title());
                view.close();
            });
        }
    }

    @Test
    void ctrlZAfterAPullLeavesWhatCameAlone() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card other = vault.createCard(track, null, "Derivadas");
            String first = track.states().get(0).id();
            String second = track.states().get(1).id();
            new LevelEditor(vault, track).setState(other, first);
            Path otherFile = root.resolve(track.folder()).resolve(".properties/cards/" + other.id() + ".yaml");
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            onFx(() -> {
                MainView view = new MainView(vault);
                new Scene(view, 1400, 850);
                view.openCard(other.id());
                Card created = view.editor.createCard("Limites", null);
                // A pull moves the other card to another state.
                Files.writeString(otherFile, Files.readString(otherFile).replace(first, second));
                view.outside.seen(otherFile);
                view.outside.apply();
                assertTrue(view.editor.undo(), "Ctrl Z was lost");
                assertFalse(track.cards().contains(created), "Ctrl Z did not take the new card away");
                assertEquals(second, other.property(StateProperty.class).orElseThrow().optionId(),
                        "Ctrl Z put back the state of before over the one that came");
                // A step that wrote a card that came changed is not undone over it.
                view.editor.setTitle(other, "Derivadas minhas");
                Files.writeString(otherFile, Files.readString(otherFile).replace("Derivadas minhas", "Derivadas de fora"));
                view.outside.seen(otherFile);
                view.outside.apply();
                assertFalse(view.editor.undo(), "Ctrl Z would write over the card that came changed");
                assertEquals("Derivadas de fora", other.title());
                view.close();
            });
        }
    }

    @Test
    void baixarReadsTheTrackOnce() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            Path file = root.resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            MainView[] view = new MainView[1];
            // A title only in memory tells whether the track was read again: a reading takes the file's.
            onFx(() -> {
                view[0] = new MainView(vault);
                new Scene(view[0], 1200, 800);
                card.setTitle("antes de ler");
                view[0].outside.hold();
                Files.writeString(file, Files.readString(file).replace("Limites", "Limites baixados"));
                view[0].outside.seen(file);
            });
            Thread.sleep(800);
            onFx(() -> {
                assertEquals("antes de ler", card.title(), "read while git was still working");
                // Baixar is done: Versões tells the app, which reads the track; then git lets go.
                view[0].reloadTrackFromDisk(track.id());
                assertEquals("Limites baixados", card.title());
                card.setTitle("depois de ler");
                view[0].outside.release();
            });
            Thread.sleep(800);
            onFx(() -> {
                assertEquals("depois de ler", card.title(), "the track was read a second time");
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

package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A note typed in and changed outside the app at the same moment, then closed before the app can
 * ask which version stays: the file keeps the version from outside, what was typed goes to a copy
 * beside it, and no question pops up later. When the tab closes and when the app quits. No window.
 */
class ConflictCopyTest {

    @TempDir
    Path root;

    @Test
    void closingTheTab() throws Exception {
        closeWithAChangeFromOutside(view -> view.notes.closeNoteEditor(), true);
    }

    @Test
    void quittingTheApp() throws Exception {
        closeWithAChangeFromOutside(view -> {
            try {
                view.close();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, false);
    }

    @Test
    void aSecondCopyGetsANumber() throws Exception {
        Path first = closeWithAChangeFromOutside(view -> view.notes.closeNoteEditor(), true);
        Path second = closeWithAChangeFromOutside(view -> view.notes.closeNoteEditor(), true);
        assertEquals("limites (minha versão).tex", first.getFileName().toString());
        assertEquals("limites (minha versão 2).tex", second.getFileName().toString());
        assertTrue(Files.exists(first), "the first copy was written over");
    }

    @Test
    void withNothingTypedThereIsNoCopy() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card limits = new LevelEditor(vault, track).createCard("Limites", null);
            Path note = root.resolve(limits.notePath());
            startFx();
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1400, 850);
                    view.openCard(limits.id());
                    view.home.openCardNote(limits.id());
                    view.applyCss();
                    view.layout();
                    // Another editor changes the note while it is open here, untouched, and the app is asked.
                    Files.writeString(note, Files.readString(note).replace("\\end{document}", "% mudado por fora\n\\end{document}"));
                    view.noteEditor.externalChange();
                    assertTrue(view.noteEditor.asking(), "the change from outside was not asked about");
                    view.notes.closeNoteEditor();
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
            assertTrue(Files.readString(note).contains("% mudado por fora"));
            try (Stream<Path> files = Files.list(note.getParent())) {
                assertTrue(files.noneMatch(f -> f.getFileName().toString().contains("minha versão")),
                        "a copy of the old note was kept with nothing typed");
            }
        }
    }

    @Test
    void theNoteOfACardTakenAwayGetsNoCopy() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            new LevelEditor(vault, track).createCard("Derivadas", null);
            startFx();
            CompletableFuture<Path> done = new CompletableFuture<>();
            List<Window> before = new CopyOnWriteArrayList<>();
            Platform.runLater(() -> {
                try {
                    before.addAll(questions());
                    MainView view = new MainView(vault);
                    new Scene(view, 1400, 850);
                    view.openCard(track.cards().getFirst().id());
                    Card created = view.editor.createCard("Limites", null);
                    Path note = root.resolve(created.notePath());
                    view.home.openCardNote(created.id());
                    view.applyCss();
                    view.layout();
                    ((CodeArea) view.noteEditor.lookup(".code-area")).insertText(0, "% escrito\n");
                    Files.writeString(note, Files.readString(note) + "\n% mudado por fora\n");
                    // The question about the change is on its way when a Ctrl Z takes the card away.
                    assertFalse(view.noteEditor.saveNow());
                    assertTrue(view.editor.undo());
                    view.afterEdit();
                    view.close();
                    done.complete(note.getParent());
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            Path folder = done.get(60, TimeUnit.SECONDS);
            CompletableFuture<Boolean> asked = new CompletableFuture<>();
            Platform.runLater(() -> Platform.runLater(() -> asked.complete(!before.containsAll(questions()))));
            assertFalse(asked.get(10, TimeUnit.SECONDS), "the question popped up for the note of a card taken away");
            try (Stream<Path> files = Files.list(folder)) {
                assertTrue(files.noneMatch(f -> f.getFileName().toString().contains("minha versão")),
                        "the note of the card taken away was written as a copy");
            }
        }
    }

    private Path closeWithAChangeFromOutside(Consumer<MainView> close, boolean appStays) throws Exception {
        String typed = "% escrito agora há pouco " + UUID.randomUUID();
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().isEmpty() ? vault.createTrack("Cálculo") : vault.tracks().getFirst();
            Card limits = track.cards().isEmpty() ? new LevelEditor(vault, track).createCard("Limites", null)
                    : track.cards().getFirst();
            Path note = root.resolve(limits.notePath());
            startFx();
            CompletableFuture<MainView> closed = new CompletableFuture<>();
            List<Window> before = new CopyOnWriteArrayList<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1400, 850);
                    view.openCard(limits.id());
                    view.home.openCardNote(limits.id());
                    view.applyCss();
                    view.layout();
                    // Typed just now, and the same note changed outside before the pause that saves.
                    ((CodeArea) view.noteEditor.lookup(".code-area")).insertText(0, typed + "\n");
                    Files.writeString(note, Files.readString(note) + "\n% mudado por fora " + typed + "\n");
                    before.addAll(questions());
                    close.accept(view);
                    closed.complete(view);
                } catch (Throwable e) {
                    closed.completeExceptionally(e);
                }
            });
            MainView view = closed.get(60, TimeUnit.SECONDS);
            // What was waiting for the app to be free has had its turn.
            CompletableFuture<Boolean> asked = new CompletableFuture<>();
            Platform.runLater(() -> Platform.runLater(() -> asked.complete(!before.containsAll(questions()))));
            assertFalse(asked.get(10, TimeUnit.SECONDS), "the question popped up for a note already closed");
            String onDisk = Files.readString(note);
            assertTrue(onDisk.contains("% mudado por fora " + typed), "the version from outside was written over");
            assertFalse(onDisk.contains("% escrito agora há pouco " + typed), "the version from outside was written over");
            Path copy;
            try (Stream<Path> files = Files.list(note.getParent())) {
                copy = files.filter(f -> f.getFileName().toString().startsWith("limites (minha versão"))
                        .filter(f -> {
                            try {
                                return Files.readString(f).contains(typed);
                            } catch (IOException e) {
                                return false;
                            }
                        }).findFirst().orElse(null);
            }
            assertTrue(copy != null, "what was typed was lost");
            assertTrue(Files.readString(copy).contains("\\begin{document}"), "the copy is not a whole .tex");
            if (appStays) {
                CompletableFuture<String> status = new CompletableFuture<>();
                Platform.runLater(() -> {
                    status.complete(view.status.getText());
                    try {
                        view.close();
                    } catch (IOException ignored) {
                        // the test is over
                    }
                });
                assertTrue(status.get(10, TimeUnit.SECONDS).contains(copy.getFileName().toString()),
                        "the app did not say where the copy is");
            }
            return copy;
        }
    }

    /** The questions about a note changed outside on screen now, left by this test or another. */
    private static List<Window> questions() {
        return Window.getWindows().stream().filter(Window::isShowing)
                .filter(w -> w instanceof Stage stage && "Nota alterada por fora".equals(stage.getTitle())).toList();
    }

    private static void startFx() {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
    }
}

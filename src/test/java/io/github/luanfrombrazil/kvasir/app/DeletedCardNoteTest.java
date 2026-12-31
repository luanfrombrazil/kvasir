package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.shell.DocumentTabs;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A card deleted with its note open: the note goes to the trash as it was last typed and is not
 * written back, the card does not come back when the vault opens again, and one Ctrl Z brings both.
 * By the bin of the card editor and by Delete in the graph. No window opens.
 */
class DeletedCardNoteTest {

    @TempDir
    Path root;

    private enum Way { BY_THE_APP, UNDONE, FROM_OUTSIDE }

    private static final BiConsumer<MainView, Card> BIN = (view, card) -> ((Button) view.cardEditor.lookup(".danger-button")).fire();

    @Test
    void byTheBinOfTheCardEditor() throws Exception {
        deleteWithTheNoteOpen(BIN, Way.BY_THE_APP);
    }

    @Test
    void byDeleteInTheGraph() throws Exception {
        deleteWithTheNoteOpen((view, card) -> view.deleteCard(card.id()), Way.BY_THE_APP);
    }

    @Test
    void byAProposalOfTheAiAccepted() throws Exception {
        deleteWithTheNoteOpen((view, card) -> {
            Draft.Change delete = Draft.Change.of(Draft.Kind.DELETE_CARD, view.editor.track().id(), Map.of("card", card.id()));
            view.ai.access().currentDraft().add(delete);
            view.ai.accept(List.of(delete.id()));
        }, Way.BY_THE_APP);
    }

    @Test
    void oneCtrlZBringsTheCardAndItsNoteBack() throws Exception {
        deleteWithTheNoteOpen(BIN, Way.UNDONE);
    }

    @Test
    void aNoteWhoseCardWentAwayMeanwhileIsNotWrittenBack() throws Exception {
        deleteWithTheNoteOpen((view, card) -> {
            // A Baixar took the card and its note away: the track is read again without it.
            try {
                Files.delete(root.resolve(card.notePath()));
                Files.delete(root.resolve(view.editor.track().folder()).resolve(".properties/cards/" + card.id() + ".yaml"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            view.reloadTrackFromDisk(view.editor.track().id());
        }, Way.FROM_OUTSIDE);
    }

    @Test
    void undoingTheCreationOfTheCardOfTheOpenNote() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            new LevelEditor(vault, track).createCard("Derivadas", null);
            startFx();
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1400, 850);
                    view.openCard(track.cards().getFirst().id());
                    Card created = view.editor.createCard("Limites", null);
                    Path note = root.resolve(created.notePath());
                    view.home.openCardNote(created.id());
                    view.applyCss();
                    view.layout();
                    ((CodeArea) view.noteEditor.lookup(".code-area")).insertText(0, "% escrito\n");
                    // A Ctrl Z, or a proposal of the AI, takes the card away while its note is open.
                    assertTrue(view.editor.undo());
                    view.afterEdit();
                    assertNull(view.noteEditor, "the note of the card taken away stayed open");
                    assertFalse(Files.exists(note), "the note of the card taken away was written back");
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    @Test
    void aNoteChangedOutsideIsAskedAboutBeforeItsCardGoes() throws Exception {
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
                    ((CodeArea) view.noteEditor.lookup(".code-area")).insertText(0, "% escrito no app\n");
                    // A Baixar brought another version of the note meanwhile.
                    Files.writeString(note, "% veio de fora\n");
                    BIN.accept(view, limits);
                    assertTrue(view.editor.track().cards().stream().anyMatch(c -> c.id().equals(limits.id())),
                            "the card went before the user chose which note stays");
                    assertNotNull(view.noteEditor, "the note closed without asking");
                    assertTrue(view.status.getText().contains("não foi excluído"), "nothing says why the card stayed");
                    assertEquals("% veio de fora\n", Files.readString(note), "the note from outside was written over");
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    @Test
    void aNoteChangedOutsideOnlyBeforeItsTextGoesWithItsCard() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card limits = setup.createCard("Limites", null);
            setup.createCard("Derivadas", null);
            Path note = root.resolve(limits.notePath());
            startFx();
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1400, 850);
                    view.openCard(limits.id());
                    view.home.openCardNote(limits.id());
                    // Only the part the editor does not show changed: nothing to ask.
                    Files.writeString(note, "% de fora\n" + Files.readString(note));
                    BIN.accept(view, limits);
                    assertTrue(view.editor.track().cards().stream().noneMatch(c -> c.id().equals(limits.id())),
                            "the card stayed although nothing was asked");
                    assertFalse(Files.exists(note));
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    @Test
    void theTabOfANoteLeftBehindGoesWithItsCard() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card limits = setup.createCard("Limites", null);
            setup.createCard("Derivadas", null);
            Path note = root.resolve(limits.notePath());
            startFx();
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1400, 850);
                    view.openCard(limits.id());
                    view.home.openCardNote(limits.id());
                    MainView.Doc tab = view.activeDoc;
                    // The start page takes the center: the note is let go, its tab stays.
                    view.openHome();
                    assertNull(view.noteEditor);
                    assertTrue(view.docs.contains(tab));
                    view.deleteCard(limits.id());
                    assertFalse(view.docs.contains(tab), "the tab of the deleted card's note stayed");
                    DocumentTabs drawn = view.lookupAll("*").stream().filter(DocumentTabs.class::isInstance)
                            .map(DocumentTabs.class::cast).findFirst().orElseThrow();
                    assertTrue(drawn.tabs().stream().noneMatch(shown -> shown.key().equals(tab.key())),
                            "the tab of the deleted card's note is still drawn");
                    view.notes.openNoteOf(tab.card());
                    assertNull(view.noteEditor, "a note of a deleted card opened");
                    assertFalse(Files.exists(note));
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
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

    private void deleteWithTheNoteOpen(BiConsumer<MainView, Card> delete, Way way) throws Exception {
        String typed = "% escrito por último " + UUID.randomUUID();
        Path note;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card limits = setup.createCard("Limites", null);
            setup.createCard("Derivadas", null);
            note = root.resolve(limits.notePath());
            Path file = note;
            startFx();
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1400, 850);
                    view.openCard(limits.id());
                    view.home.openCardNote(limits.id());
                    // Without a window the panes get their parts only when asked.
                    view.applyCss();
                    view.layout();
                    // Typed just now: the pause that saves has not ended.
                    ((CodeArea) view.noteEditor.lookup(".code-area")).insertText(0, typed + "\n");
                    delete.accept(view, limits);
                    assertNull(view.noteEditor, "the note stayed open");
                    assertFalse(Files.exists(file), "the note of the deleted card was written back");
                    assertTrue(view.editor.track().cards().stream().noneMatch(c -> c.id().equals(limits.id())));
                    if (way != Way.FROM_OUTSIDE) {
                        assertTrue(inTheTrash(typed), "the note went to the trash without what was typed last");
                    }
                    if (way == Way.UNDONE) {
                        assertTrue(view.editor.undo(), "nothing to undo");
                        assertTrue(view.editor.track().cards().stream().anyMatch(c -> c.id().equals(limits.id())),
                                "one Ctrl Z did not bring the card back");
                        assertTrue(Files.readString(file).contains(typed), "Ctrl Z did not bring the note back as typed");
                    }
                    view.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
        try (Vault again = Vault.open(root)) {
            boolean back = way == Way.UNDONE;
            assertEquals(back ? 2 : 1, again.tracks().getFirst().cards().size(), "the deleted card came back");
            assertEquals(back, Files.exists(note), "the note of the deleted card is in the track");
        }
    }

    private static boolean inTheTrash(String text) throws IOException {
        Path files = Path.of(System.getProperty("kvasir.trash", "target/trash"), "files");
        if (!Files.isDirectory(files)) {
            return false;
        }
        try (Stream<Path> trashed = Files.list(files)) {
            return trashed.anyMatch(file -> {
                try {
                    return Files.isRegularFile(file) && Files.readString(file).contains(text);
                } catch (IOException unreadable) {
                    return false;
                }
            });
        }
    }
}

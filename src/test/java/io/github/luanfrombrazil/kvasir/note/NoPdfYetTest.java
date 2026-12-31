package io.github.luanfrombrazil.kvasir.note;

import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** A note never compiled has no paper beside it: the editor takes the whole width. */
class NoPdfYetTest {

    @TempDir
    Path root;

    @Test
    void thePaperShowsOnlyOnceThereIsAPdf() throws Exception {
        Path tex = root.resolve("Limites.tex");
        Files.writeString(tex, "\\begin{document}\nLimites\n\\end{document}");
        Path cache = Files.createDirectories(root.resolve("cache"));
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                NoteEditorPane fresh = pane(tex, cache);
                if (fresh.paperShown()) {
                    throw new AssertionError("a note with no PDF shows the paper");
                }
                Files.writeString(cache.resolve("Limites.pdf"), "%PDF-1.4");
                NoteEditorPane compiled = pane(tex, cache);
                if (!compiled.paperShown()) {
                    throw new AssertionError("a note with its PDF does not show the paper");
                }
                // The button of the paper puts it away, for only the note, and brings it back.
                compiled.applyCss();
                var paperButton = (javafx.scene.control.ToggleButton) compiled.lookupAll(".icon-button").stream()
                        .filter(node -> node instanceof javafx.scene.control.ToggleButton toggle && toggle.getTooltip() != null
                                && toggle.getTooltip().getText().equals("Mostrar o PDF ao lado"))
                        .findFirst().orElseThrow();
                paperButton.fire();
                if (compiled.paperShown()) {
                    throw new AssertionError("the button did not put the paper away");
                }
                paperButton.fire();
                if (!compiled.paperShown()) {
                    throw new AssertionError("the button did not bring the paper back");
                }
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static NoteEditorPane pane(Path tex, Path cache) throws java.io.IOException {
        NoteEditorPane pane = new NoteEditorPane(() -> tex, cache, () -> "\\documentclass{article}", () -> "Limites",
                List::of, () -> {
        });
        new Scene(pane, 1200, 700);
        return pane;
    }
}

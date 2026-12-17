package io.github.luanfrombrazil.secondbrain.note;

import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The editor of a .md note: its keys and buttons write Markdown, and the file is saved as it is. No window. */
class MarkdownEditorTest {

    @TempDir
    Path root;

    @Test
    void enterContinuesListsAndEndsThem() {
        TexEdits.Edit next = MarkdownEdits.enter("- um", 4);
        assertEquals("\n- ", next.text());
        assertEquals("\n3. ", MarkdownEdits.enter("2. dois", 7).text());
        assertEquals("\n  - [ ] ", MarkdownEdits.enter("  - [x] feito", 13).text());
        TexEdits.Edit end = MarkdownEdits.enter("- um\n- ", 7);
        assertEquals(5, end.start());
        assertEquals("", end.text());
        assertEquals("\n> ", MarkdownEdits.enter("> citação", 9).text());
        assertEquals("\n  ", MarkdownEdits.enter("  texto", 7).text());
    }

    @Test
    void headingsListsFiguresAndTables() {
        assertEquals("## Limites", MarkdownEdits.heading("# Limites", 3, 3, 2).text());
        assertEquals("Limites", MarkdownEdits.heading("### Limites", 0, 0, 0).text());
        assertEquals("- a\n- b", MarkdownEdits.list("a\nb", 0, 3).text());
        assertEquals("1. a\n2. b", MarkdownEdits.list("- a\n- b", 0, 7).text());
        assertEquals("- [ ] a", MarkdownEdits.list("1. a", 0, 0).text());
        assertEquals("a", MarkdownEdits.list("- [ ] a", 0, 0).text());
        TexEdits.Edit figure = MarkdownEdits.figure("", 0, "limites/Gráfico 1.png", "Gráfico 1");
        assertEquals("![Gráfico 1](<limites/Gráfico 1.png>)\n", figure.text());
        assertEquals("Gráfico 1", figure.text().substring(figure.selectStart(), figure.selectEnd()));
        String table = MarkdownEdits.table("", 0, 2, 2).text();
        assertEquals("| Coluna 1 | Coluna 2 |\n| --- | --- |\n|   |   |\n", table);
    }

    @Test
    void thePaperDrawsTheFormulasAndKeepsTheLines() throws Exception {
        Path cache = Files.createDirectories(root.resolve("katex"));
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Object[]> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            MarkdownPaper paper = new MarkdownPaper(cache, root);
            new Scene(paper, 800, 600);
            paper.view().getEngine().getLoadWorker().stateProperty().addListener((o, a, state) -> {
                if (state == javafx.concurrent.Worker.State.SUCCEEDED) {
                    Platform.runLater(() -> {
                        var engine = paper.view().getEngine();
                        Object katex = engine.executeScript("document.querySelectorAll('.katex').length");
                        Object line = engine.executeScript("document.querySelector('h2').getAttribute('data-line')");
                        Object title = engine.executeScript("document.querySelector('.note-title').textContent");
                        result.complete(new Object[]{katex, line, title});
                    });
                }
            });
            paper.show("Limites", "Texto $x^2$\n\n## Parte\n\n$$\\int_0^1 x\\,dx$$\n");
        });
        Object[] found = result.get(60, TimeUnit.SECONDS);
        assertEquals(2, ((Number) found[0]).intValue(), "formulas drawn by KaTeX");
        assertEquals("2", found[1]);
        assertEquals("Limites", found[2]);
    }

    @Test
    void theNoteIsSavedAsWrittenWithItsPaperBeside() throws Exception {
        Path md = root.resolve("limites.md");
        Files.writeString(md, "# Ideia\n");
        Path cache = Files.createDirectories(root.resolve("cache").resolve("card"));
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                NoteEditorPane pane = new NoteEditorPane(() -> md, cache, () -> "\\documentclass{article}",
                        () -> "Limites", List::of, () -> {
                });
                new Scene(pane, 1200, 700);
                if (!pane.markdown() || !pane.paperShown()) {
                    throw new AssertionError("a .md shows its paper from the start");
                }
                pane.area().replaceText("# Ideia\n\nSeja $x^2$.");
                pane.saveNow();
                assertEquals("# Ideia\n\nSeja $x^2$.", Files.readString(md));
                // KaTeX went to the cache beside the card's, for every .md to use.
                assertTrue(Files.exists(root.resolve("cache").resolve("katex").resolve(MarkdownPage.KATEX_VERSION)
                        .resolve("katex.min.js")));
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }
}

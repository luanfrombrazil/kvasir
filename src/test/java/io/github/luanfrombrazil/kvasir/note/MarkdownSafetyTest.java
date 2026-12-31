package io.github.luanfrombrazil.kvasir.note;

import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.web.WebEngine;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A .md note may come from someone else (an imported track, a .zip, the AI): its HTML is shown as
 * text, its links keep only the web, e-mail and other notes, and only a click on a link of the web
 * opens something outside the app. No window.
 */
class MarkdownSafetyTest {

    @TempDir
    Path root;

    @BeforeAll
    static void toolkit() {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
    }

    @Test
    void theHtmlOfTheNoteIsShownAsText() {
        String html = MarkdownRenderer.body("""
                <script>window.status = 'open:https://exemplo.com'</script>

                <img src="x" onerror="window.status = 'open:https://exemplo.com'">

                Texto com <b onclick="alert(1)">negrito</b> e <iframe src="https://exemplo.com"></iframe>.
                """);
        assertFalse(html.contains("<script"), html);
        assertFalse(html.contains("<img"), html);
        assertFalse(html.contains("<b "), html);
        assertFalse(html.contains("<iframe"), html);
        assertTrue(html.contains("&lt;script&gt;"), html);
        assertTrue(html.contains("&lt;b onclick="), html);
    }

    @Test
    void theLinksKeepOnlyTheWebEmailAndOtherNotes() {
        String html = MarkdownRenderer.body("""
                [script](javascript:alert(1)) [web](https://exemplo.com/a) [e-mail](mailto:a@exemplo.com)
                [arquivo](file:///etc/passwd) [dados](data:text/html,oi) [[Limites]]

                ![figura](figura.png) ![script](javascript:alert(1)) ![embutida](data:image/png;base64,AAAA)

                ![rede](//servidor/pasta/a.png) ![rede](\\\\\\\\servidor\\\\c.png) [rede](//servidor/b)

                ![rede](&#1;//servidor/d.png) ![rede](/&#10;/servidor/e.png) ![rede](</&#9;/servidor/f.png>)
                """);
        assertFalse(html.contains("javascript:"), html);
        assertFalse(html.contains("file:"), html);
        assertFalse(html.contains("data:text"), html);
        // Without a scheme, two slashes would fetch from another computer of the network.
        assertFalse(html.contains("servidor"), html);
        assertTrue(html.contains("href=\"https://exemplo.com/a\""), html);
        assertTrue(html.contains("href=\"mailto:a@exemplo.com\""), html);
        assertTrue(html.contains("href=\"note:Limites\""), html);
        assertTrue(html.contains("src=\"figura.png\""), html);
        assertTrue(html.contains("src=\"data:image/png;base64,AAAA\""), html);
    }

    @Test
    void onlyAClickOnALinkOfTheWebOpensSomething() throws Exception {
        List<String> opened = new CopyOnWriteArrayList<>();
        List<String> notes = new CopyOnWriteArrayList<>();
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            MarkdownPaper paper = new MarkdownPaper(null, root);
            new Scene(paper, 800, 600);
            paper.setOnOpen(opened::add);
            paper.setOnNote(notes::add);
            WebEngine engine = paper.view().getEngine();
            engine.getLoadWorker().stateProperty().addListener((o, a, state) -> {
                if (state == Worker.State.SUCCEEDED) {
                    Platform.runLater(() -> {
                        try {
                            // A script of the page that sends the app somewhere without a click.
                            engine.executeScript("window.status = 'open:file:///etc/passwd'; window.status = '';");
                            // Then a click on each link: the web, a file beside the note, another note.
                            engine.executeScript("document.querySelectorAll('#content a').forEach(a => a.click())");
                            done.complete(null);
                        } catch (RuntimeException e) {
                            done.completeExceptionally(e);
                        }
                    });
                }
            });
            paper.show("Nota de fora", """
                    <script>window.status = 'open:https://exemplo.com/sozinho'; window.status = '';</script>

                    <img src="x" onerror="window.status = 'open:https://exemplo.com/erro'; window.status = '';">

                    [web](https://exemplo.com/clicado) [arquivo](relatorio.pdf) [[Limites]]
                    """);
        });
        done.get(60, TimeUnit.SECONDS);
        // The picture that fails to load gets a moment to try its script.
        Thread.sleep(500);
        CompletableFuture<Void> settled = new CompletableFuture<>();
        Platform.runLater(() -> settled.complete(null));
        settled.get(10, TimeUnit.SECONDS);
        assertEquals(List.of("https://exemplo.com/clicado"), opened);
        assertEquals(List.of("Limites"), notes);
    }
}

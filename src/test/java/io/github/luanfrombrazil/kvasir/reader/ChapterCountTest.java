package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The chapters of an EPUB, by which the tabs of its marks are placed on its cover in the Estante (N-27). */
class ChapterCountTest {

    @TempDir
    Path folder;

    @Test
    void anEpubOfFiveChaptersHasFive() throws Exception {
        Path book = TestBooks.epub(folder.resolve("livro.epub"), "Um", "Dois", "Três", "Quatro", "Cinco");
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Integer> count = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ReaderView reader = ReaderView.open(book, "Livro", ReaderSettings.DEFAULT, 0, 0, new ReaderView.Host() {
                    @Override
                    public void moved(int chapter, double fraction, int page, int pages, double progress) {
                    }

                    @Override
                    public void settingsChanged(ReaderSettings before, ReaderSettings after) {
                    }

                    @Override
                    public void back() {
                    }
                });
                count.complete(reader.chapterCount());
            } catch (Throwable e) {
                count.completeExceptionally(e);
            }
        });
        assertEquals(5, count.get(30, TimeUnit.SECONDS));
    }
}

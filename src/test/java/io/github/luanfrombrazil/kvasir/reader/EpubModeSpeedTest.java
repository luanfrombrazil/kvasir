package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * How long a big book takes to change between one page, two pages and scroll, and whether it
 * stays on the same chapter. Only runs with: mvn test -Depub=path/to/book.epub -Dtest=EpubModeSpeedTest
 */
@EnabledIfSystemProperty(named = "epub", matches = ".+")
class EpubModeSpeedTest {

    @Test
    void changingModeIsQuickAndKeepsThePlace() throws Exception {
        Path book = Path.of(System.getProperty("epub"));
        CompletableFuture<List<String>> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                ReaderView reader = ReaderView.open(book, "Livro", ReaderSettings.DEFAULT, 5, 0.4, new ReaderView.Host() {
                    @Override
                    public void back() {
                    }

                    @Override
                    public void moved(int chapter, double fraction, int page, int pages, double progress) {
                    }

                    @Override
                    public void settingsChanged(ReaderSettings settings) {
                    }

                    @Override
                    public void theater(boolean on) {
                    }
                });
                Scene scene = new Scene(reader, 1400, 820);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                reader.applyCss();
                reader.layout();
                List<String> times = new ArrayList<>();
                String startedAt = reader.where();
                ReaderSettings.Mode[] modes = {ReaderSettings.Mode.DOUBLE, ReaderSettings.Mode.SCROLL,
                        ReaderSettings.Mode.SINGLE, ReaderSettings.Mode.SCROLL, ReaderSettings.Mode.DOUBLE,
                        ReaderSettings.Mode.SINGLE, ReaderSettings.Mode.DOUBLE, ReaderSettings.Mode.SCROLL, ReaderSettings.Mode.SINGLE};
                for (ReaderSettings.Mode mode : modes) {
                    long start = System.nanoTime();
                    reader.use(ReaderSettings.DEFAULT.with(mode));
                    reader.applyCss();
                    reader.layout();
                    long ms = (System.nanoTime() - start) / 1_000_000;
                    times.add(mode + " " + ms + " ms " + reader.where());
                }
                times.add("start " + startedAt + " end " + reader.where());
                done.complete(times);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        List<String> times = done.get(120, TimeUnit.SECONDS);
        times.forEach(System.out::println);
    }
}

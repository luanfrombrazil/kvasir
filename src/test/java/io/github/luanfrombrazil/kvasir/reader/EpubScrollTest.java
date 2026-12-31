package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The infinite scroll of an EPUB (N-11): with chapters shorter than the screen it comes to rest. */
class EpubScrollTest {

    @Test
    void shortChaptersComeToRest() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        List<EpubBook.Chapter> chapters = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            chapters.add(new EpubBook.Chapter("Capítulo " + i, List.of(new EpubBook.Block(1, "Capítulo " + i),
                    new EpubBook.Block(0, "Um parágrafo curto do capítulo " + i + "."))));
        }
        AtomicInteger changes = new AtomicInteger();
        AtomicReference<Node> scrolled = new AtomicReference<>();
        CompletableFuture<Void> shown = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                EpubPages pages = new EpubPages(chapters);
                Scene scene = new Scene(new StackPane(pages.node()), 1000, 800);
                pages.apply(ReaderSettings.DEFAULT.with(ReaderSettings.Mode.SCROLL));
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                pages.go(new Pages.Position(15, 0));
                scene.getRoot().layout();
                scrolled.set(pages.node().lookup(".reader-scroll"));
                Node content = ((ScrollPane) scrolled.get()).getContent();
                set(content).getChildrenUnmodifiable().addListener((ListChangeListener<Node>) c -> changes.incrementAndGet());
                shown.complete(null);
            } catch (Throwable e) {
                shown.completeExceptionally(e);
            }
        });
        shown.get(30, TimeUnit.SECONDS);
        // The reader scrolls a little: the chapters around come in.
        onFx(() -> {
            ScrollPane scroll = (ScrollPane) scrolled.get();
            scroll.setVvalue(0.5);
            return 0;
        });
        Thread.sleep(1500);
        int settled = onFx(changes::get);
        Thread.sleep(1500);
        assertEquals(settled, onFx(changes::get), "the scroll goes on setting and dropping chapters");
    }

    /** The box that holds the chapters set: the first one inside what the scroll shows. */
    private static Parent set(Node content) {
        return (Parent) ((Parent) content).getChildrenUnmodifiable().getFirst();
    }

    private interface Read {
        int get();
    }

    private static int onFx(Read read) throws Exception {
        CompletableFuture<Integer> value = new CompletableFuture<>();
        Platform.runLater(() -> value.complete(read.get()));
        return value.get(30, TimeUnit.SECONDS);
    }
}

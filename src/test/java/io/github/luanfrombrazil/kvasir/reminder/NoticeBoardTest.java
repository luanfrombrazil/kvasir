package io.github.luanfrombrazil.kvasir.reminder;

import javafx.application.Platform;
import javafx.scene.Node;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** More notices than the board shows wait their turn (N-26): closing them one by one, each one is seen. */
class NoticeBoardTest {

    @Test
    void sixNoticesAreAllSeen() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Set<Object>> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                NoticeBoard board = new NoticeBoard();
                for (int i = 1; i <= 6; i++) {
                    board.show(new NoticeBoard.Notice("n" + i, "Lembrete", "Aviso " + i, "", null, List.of()));
                }
                Set<Object> seen = new LinkedHashSet<>();
                while (!board.getChildren().isEmpty()) {
                    board.getChildren().forEach(box -> seen.add(box.getUserData()));
                    Node first = board.getChildren().getFirst();
                    board.remove((String) first.getUserData());
                }
                done.complete(seen);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        assertEquals(Set.of("n1", "n2", "n3", "n4", "n5", "n6"), done.get(30, TimeUnit.SECONDS));
    }
}

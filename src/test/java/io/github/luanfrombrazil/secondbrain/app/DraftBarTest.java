package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.mcp.Draft;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bar of the draft, built without a window: one line per change, deletions struck through. */
class DraftBarTest {

    @Test
    void showsEachChangeAndHidesWhenEmpty() throws Exception {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        List<String> asked = new ArrayList<>();
        CompletableFuture<Void> done = new CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            try {
                DraftBar bar = new DraftBar(new DraftBar.Host() {
                    @Override
                    public void acceptAll() {
                        asked.add("all");
                    }

                    @Override
                    public void refuseAll() {
                        asked.add("none");
                    }

                    @Override
                    public void accept(String changeId) {
                        asked.add("accept " + changeId);
                    }

                    @Override
                    public void refuse(String changeId) {
                        asked.add("refuse " + changeId);
                    }

                    @Override
                    public void edit(Draft.Change change) {
                        asked.add("edit");
                    }
                });
                assertFalse(bar.isVisible());
                bar.show(List.of(
                        Draft.Change.of(Draft.Kind.CREATE_CARD, "t", Map.of("title", "Derivadas")),
                        Draft.Change.of(Draft.Kind.DELETE_CARD, "t", Map.of("card", "c1", "cardTitle", "Limites"))));
                assertTrue(bar.isVisible());
                assertEquals(List.of("Novo card: Derivadas", "Excluir o card Limites"), bar.lines());
                assertFalse(bar.struck(0));
                assertTrue(bar.struck(1));
                bar.show(List.of());
                assertFalse(bar.isVisible());
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(10, TimeUnit.SECONDS);
    }
}

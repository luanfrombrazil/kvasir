package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.mcp.McpTexts;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The editors of what the AI reads: a recipe made new, deleted and the defaults restored. No window opens. */
class McpTextsPageTest {

    private static List<Node> all(Node node) {
        List<Node> found = new ArrayList<>(List.of(node));
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> found.addAll(all(child)));
        }
        return found;
    }

    private static Button button(Node page, String text) {
        return all(page).stream().filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError(text));
    }

    @Test
    void recipesAreMadeDeletedAndRestored() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                McpTexts texts = McpTexts.defaults();
                Node page = new McpTextsPage(texts).build();
                List<ComboBox<?>> boxes = all(page).stream().filter(n -> n instanceof ComboBox<?>)
                        .<ComboBox<?>>map(n -> (ComboBox<?>) n).toList();
                assertEquals(2, boxes.size());
                assertEquals(McpTexts.toolNames().size(), boxes.getFirst().getItems().size());
                assertEquals(3, boxes.get(1).getItems().size());

                button(page, "Nova receita").fire();
                assertEquals(4, texts.recipes().size());
                assertEquals("receita-1", boxes.get(1).getValue());
                button(page, "Apagar").fire();
                button(page, "Apagar").fire();
                assertEquals(2, texts.recipes().size());
                assertTrue(texts.recipesChanged());
                button(page, "Restaurar todas").fire();
                assertEquals(3, texts.recipes().size());
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}

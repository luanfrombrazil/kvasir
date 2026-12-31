package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Only a Módulo has the button that opens the inner graph in the card editor.
 * Only runs with: mvn test -Dcapture=true -Dtest=InnerGraphButtonTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class InnerGraphButtonTest {

    @TempDir
    Path root;

    @Test
    void onlyTheModuleShowsTheInnerGraphButton() throws Exception {
        List<String> failures = new ArrayList<>();
        CountDownLatch end = new CountDownLatch(1);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            List<Card> cards = new ArrayList<>();
            for (CardShape shape : CardShape.values()) {
                Card card = editor.createCard(shape.name(), null);
                editor.setShape(card, shape);
                cards.add(card);
            }
            Runnable work = () -> {
                try {
                    for (Card card : cards) {
                        boolean shown = innerButtons(editor, card) > 0;
                        boolean module = card.shape() == CardShape.CONTAINER;
                        if (shown != module) {
                            failures.add(card.shape() + (shown ? " shows the button" : " lacks the button"));
                        }
                    }
                } catch (Throwable e) {
                    failures.add(e.toString());
                } finally {
                    end.countDown();
                }
            };
            try {
                Platform.startup(work);
            } catch (IllegalStateException alreadyStarted) {
                Platform.runLater(work);
            }
            assertTrue(end.await(60, TimeUnit.SECONDS));
        }
        assertEquals(List.of(), failures);
    }

    private static long innerButtons(LevelEditor editor, Card card) {
        CardEditorPane pane = new CardEditorPane(editor, card, new CardEditorPane.Host() {
            @Override
            public void edited() {
            }

            @Override
            public void showError(IOException error) {
            }

            @Override
            public void close() {
            }

            @Override
            public void openInnerGraph(Card c) {
            }

            @Override
            public void openNote(Card c) {
            }
        });
        new Scene(pane, 600, 800);
        pane.applyCss();
        pane.layout();
        return pane.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getTooltip() != null && "Grafo interno".equals(b.getTooltip().getText())).count();
    }
}

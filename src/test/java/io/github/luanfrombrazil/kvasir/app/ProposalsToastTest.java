package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.track.Track;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The notice over a graph with proposals: this graph or the whole track. No window opens. */
class ProposalsToastTest {

    @Test
    void acceptsTheGraphsOrTheTracksProposals() throws Exception {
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
                Track track = new Track("t1", "Cálculo", "#888888", "calculo");
                Draft draft = new Draft();
                Draft.Change here = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), new LinkedHashMap<>(Map.of("title", "A")));
                Draft.Change inside = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), new LinkedHashMap<>(Map.of("title", "B")));
                Draft.Change other = Draft.Change.of(Draft.Kind.CREATE_CARD, "outra", new LinkedHashMap<>(Map.of("title", "C")));
                draft.add(here);
                draft.add(inside);
                draft.add(other);
                List<List<String>> accepted = new ArrayList<>();
                StackPane area = new StackPane();
                ProposalsToast toast = new ProposalsToast(area, new ProposalsToast.Actions() {
                    @Override
                    public void accept(List<String> changeIds) {
                        accepted.add(changeIds);
                    }

                    @Override
                    public void refuse(List<String> changeIds) {
                    }
                });
                toast.show(List.of(), track, draft);
                assertFalse(toast.shown());
                toast.show(List.of(here.id()), track, draft);
                assertTrue(toast.shown());
                assertEquals("1 proposta", toast.countText());
                Button accept = (Button) area.lookupAll(".proposal-accept").iterator().next();
                accept.fire();
                toast.chooseTrack();
                assertEquals("2 propostas", toast.countText());
                accept.fire();
                assertEquals(List.of(List.of(here.id()), List.of(here.id(), inside.id())), accepted);
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}

package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.view.Proposal;
import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.track.Connections;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the AI proposed goes into the graph as teal ghosts, copies, hatched cards and dashed arrows (M-15 to M-21). */
class ProposalsTest {

    @TempDir
    Path root;

    private static Map<String, Object> fields(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    @Test
    void eachProposalIsDrawnWhereItBelongs() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card limits = vault.createCard(track, null, "Limites");
            Card series = vault.createCard(track, null, "Séries");
            Card old = vault.createCard(track, null, "Velho");
            Connections.connect(track.cards(), limits, series);

            Draft draft = new Draft();
            Draft.Change derivatives = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(),
                    fields("title", "Derivadas", "dependencies", List.of(limits.id()), "tasks", List.of("Ler")));
            draft.add(derivatives);
            Draft.Change chain = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(),
                    fields("title", "Cadeia", "dependencies", List.of(Draft.REFERENCE + derivatives.id())));
            draft.add(chain);
            Draft.Change inner = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(),
                    fields("title", "Dentro", "parent", limits.id()));
            draft.add(inner);
            Draft.Change rename = Draft.Change.of(Draft.Kind.UPDATE_CARD, track.id(),
                    fields("card", series.id(), "title", "Séries de potências", "addTasks", List.of("Exercícios")));
            draft.add(rename);
            Draft.Change arrow = Draft.Change.of(Draft.Kind.UPDATE_CARD, track.id(),
                    fields("card", old.id(), "cardTitle", "Velho", "addDependencies", List.of(limits.id())));
            draft.add(arrow);
            Draft.Change cycle = Draft.Change.of(Draft.Kind.UPDATE_CARD, track.id(),
                    fields("card", limits.id(), "addDependencies", List.of(series.id())));
            draft.add(cycle);
            Draft.Change delete = Draft.Change.of(Draft.Kind.DELETE_CARD, track.id(), fields("card", old.id()));
            draft.add(delete);
            Draft.Change deck = Draft.Change.of(Draft.Kind.CREATE_DECK, track.id(), fields("name", "Limites",
                    "cards", List.of(limits.id()), "flashcards", List.of(Map.of("front", "a"), Map.of("front", "b"))));
            draft.add(deck);

            TrackGraphBridge.View built = TrackGraphBridge.build(track, track.cards(), card -> "");
            Proposals.Overlay overlay = Proposals.overlay(built, track, null, track.cards(), draft);
            Map<String, Proposal> marks = overlay.marks();

            String ghost = Proposals.node(derivatives.id());
            assertEquals(Proposal.Kind.NEW, marks.get(ghost).kind());
            assertEquals(Palette.PROPOSAL, overlay.view().cards().get(ghost).stateColor());
            assertEquals(1, overlay.view().cards().get(ghost).tasks().size());
            assertTrue(overlay.view().graph().connections().contains(new Edge(limits.id(), ghost)));
            assertTrue(overlay.view().graph().connections().contains(new Edge(ghost, Proposals.node(chain.id()))),
                    "a ghost may depend on another ghost");
            assertFalse(overlay.view().cards().containsKey(Proposals.node(inner.id())), "it belongs to an inner graph");

            String copy = Proposals.node(rename.id());
            assertEquals(Proposal.Kind.CHANGE, marks.get(copy).kind());
            assertEquals("Séries de potências", overlay.view().cards().get(copy).title());
            assertEquals("Séries", overlay.view().cards().get(series.id()).title(), "the original stays as it is");
            assertTrue(overlay.view().graph().connections().contains(new Edge(limits.id(), copy)),
                    "the copy keeps the arrows of the original");
            Node copyNode = overlay.view().graph().nodes().stream().filter(n -> n.id().equals(copy)).findFirst().orElseThrow();
            assertEquals(series.column(), copyNode.column());

            assertFalse(marks.containsKey(Proposals.node(arrow.id())), "only arrows: no copy");
            assertEquals(arrow.id(), overlay.edges().get(new Edge(limits.id(), old.id())));
            assertFalse(overlay.edges().containsKey(new Edge(series.id(), limits.id())), "a cycle is never drawn");

            assertEquals(new Proposal(delete.id(), Proposal.Kind.DELETE), marks.get(old.id()));
            assertTrue(marks.get(Proposals.node(deck.id())).ghost());
            assertTrue(overlay.view().graph().links().contains(new Edge(Proposals.node(deck.id()), limits.id())));

            Proposals.Overlay insideLimits = Proposals.overlay(TrackGraphBridge.build(track, limits.innerCards(), c -> ""),
                    track, limits, limits.innerCards(), draft);
            assertEquals(List.of(Proposals.node(inner.id())), List.copyOf(insideLimits.marks().keySet()));
        }
    }

    @Test
    void aGhostLooksLikeTheCardOfItsType() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Draft draft = new Draft();
            Draft.Change module = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(),
                    fields("title", "Cálculo I", "shape", "container"));
            draft.add(module);
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(),
                    fields("title", "Limites", "parent", Draft.REFERENCE + module.id())));
            Draft.Change video = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Aula: Limites",
                    "shape", "video", "videos", List.of("https://www.youtube.com/watch?v=dQw4w9WgXcQ")));
            draft.add(video);
            Draft.Change note = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Formulário",
                    "shape", "note", "color", "pink", "note", "sen² + cos² = 1"));
            draft.add(note);

            Proposals.Overlay overlay = Proposals.overlay(TrackGraphBridge.build(track, track.cards(), c -> ""),
                    track, null, track.cards(), draft);
            var cards = overlay.view().cards();
            var moduleGhost = cards.get(Proposals.node(module.id()));
            assertTrue(moduleGhost.look() instanceof io.github.luanfrombrazil.kvasir.graph.view.data.Look.Container,
                    String.valueOf(moduleGhost.look()));
            assertTrue(moduleGhost.hasInnerGraph());
            assertEquals(Palette.PROPOSAL, moduleGhost.stateColor());
            assertTrue(cards.get(Proposals.node(video.id())).look() instanceof io.github.luanfrombrazil.kvasir.graph.view.data.Look.Video);
            assertTrue(cards.get(Proposals.node(note.id())).look() instanceof io.github.luanfrombrazil.kvasir.graph.view.data.Look.Note);
            assertEquals(3, overlay.marks().size(), "the card inside the Módulo is in its inner graph");
        }
    }

    @Test
    void searchingOrigemIaKeepsTheCardsTheAiMade() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card mine = vault.createCard(track, null, "Limites");
            Card made = vault.createCard(track, null, "Limites laterais");
            var found = SearchBridge.find(vault.tracks(), "limites origem:IA", c -> "", java.util.Set.of(made.id()));
            assertEquals(List.of(made.id()), found.stream().map(r -> r.id()).toList());
            assertEquals(2, SearchBridge.find(vault.tracks(), "limites", c -> "", java.util.Set.of(made.id())).size());
            assertFalse(mine.id().equals(made.id()));
        }
    }
}

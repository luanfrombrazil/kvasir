package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.dag.Dag;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.view.Proposal;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.mcp.ProposedCard;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Palette;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Puts what the AI proposed into the graph of one level (M-15 to M-21), with no bar or list: a
 * new card is a teal ghost; a change of a card is a ghost copy beside it, with the new version;
 * a card to delete is marked to be hatched; a proposed arrow is teal and dashed, and follows its
 * ghost, or gets its own check and X between two cards that exist; a new deck is a ghost too.
 */
final class Proposals {

    /** The level with the proposals in it, and what the graph draws teal. */
    record Overlay(TrackGraphBridge.View view, Map<String, Proposal> marks, Map<Edge, String> edges) {
    }

    /** The fields of a change that only touch dependencies: no copy, only arrows. */
    private static final Set<String> ONLY_ARROWS = Set.of("card", "cardTitle", "addDependencies", "removeDependencies");

    private Proposals() {
    }

    /** The node id of the ghost of a change. */
    static String node(String changeId) {
        return Draft.REFERENCE + changeId;
    }

    /**
     * @param parent the card whose inner graph this is, or null for the track's root
     * @param level  the cards of this level, as they are
     */
    static Overlay overlay(TrackGraphBridge.View data, Track track, Card parent, List<Card> level, Draft draft) {
        return overlay(data, track, parent, level, draft, TrackGraphBridge.Context.NONE);
    }

    /** @param context the thumbnails and the Biblioteca, so a ghost shows its videos and works as the card would */
    static Overlay overlay(TrackGraphBridge.View data, Track track, Card parent, List<Card> level, Draft draft,
                           TrackGraphBridge.Context context) {
        return overlay(data, track, parent, level, draft, context, id -> null);
    }

    /**
     * @param placed where the graph has a card now, as {x, y}, or null: a ghost of a card that was
     *               never dragged stands beside it there, not anywhere the layout puts it
     */
    static Overlay overlay(TrackGraphBridge.View data, Track track, Card parent, List<Card> level, Draft draft,
                           TrackGraphBridge.Context context, Function<String, double[]> placed) {
        if (draft == null || draft.isEmpty()) {
            return new Overlay(data, Map.of(), Map.of());
        }
        String owner = parent == null ? null : parent.id();
        Map<String, Card> here = new HashMap<>();
        level.forEach(card -> here.put(card.id(), card));
        List<Node> nodes = new ArrayList<>(data.graph().nodes());
        List<Edge> connections = new ArrayList<>(data.graph().connections());
        List<Edge> links = new ArrayList<>(data.graph().links());
        Map<String, CardData> cards = new LinkedHashMap<>(data.cards());
        Map<String, Proposal> marks = new LinkedHashMap<>();
        Map<Edge, String> edges = new LinkedHashMap<>();
        Set<String> ids = new HashSet<>(cards.keySet());

        // The ghosts first, so the arrows between them find both ends.
        for (Draft.Change change : draft.changes()) {
            switch (change.kind()) {
                case CREATE_CARD -> {
                    if (Objects.equals(track.id(), change.trackId()) && Objects.equals(owner, change.text("parent"))) {
                        String id = node(change.id());
                        nodes.add(new Node(id, null, null));
                        cards.put(id, TrackGraphBridge.proposed(track, ProposedCard.preview(draft, change),
                                ProposedCard.note(change), level, context));
                        marks.put(id, new Proposal(change.id(), Proposal.Kind.NEW));
                        ids.add(id);
                    }
                }
                case UPDATE_CARD, WRITE_NOTE -> {
                    Card card = here.get(change.text("card"));
                    if (card != null && !(change.kind() == Draft.Kind.UPDATE_CARD && onlyArrows(change))) {
                        String id = node(change.id());
                        double[] fixed = card.fixedPoint() != null ? card.fixedPoint() : placed.apply(card.id());
                        nodes.add(new Node(id, null, fixed == null ? null
                                : new Point(fixed[0] + Node.WIDTH + 40, fixed[1]), card.column()));
                        cards.put(id, copy(id, cards.get(card.id()), change));
                        marks.put(id, new Proposal(change.id(), Proposal.Kind.CHANGE));
                        ids.add(id);
                    }
                }
                case DELETE_CARD -> {
                    if (here.containsKey(change.text("card"))) {
                        marks.put(change.text("card"), new Proposal(change.id(), Proposal.Kind.DELETE));
                    }
                }
                case DELETE_DECK -> {
                    String id = TrackGraphBridge.DECK_NODE + change.text("deck");
                    if (cards.containsKey(id)) {
                        marks.put(id, new Proposal(change.id(), Proposal.Kind.DELETE));
                    }
                }
                case CREATE_DECK -> {
                    List<String> linked = change.list("cards").stream().map(String::valueOf).filter(ids::contains).toList();
                    if (Objects.equals(track.id(), change.trackId()) && (!linked.isEmpty()
                            || owner == null && change.list("cards").isEmpty())) {
                        String id = node(change.id());
                        nodes.add(new Node(id, null, null));
                        int size = change.list("flashcards").size();
                        cards.put(id, new CardData(id, Objects.requireNonNullElse(change.text("name"), "Baralho"),
                                Palette.PROPOSAL, 0, 0.5, List.of(), List.of(), false, false, false, true,
                                new Look.Deck(size, 0, 0, size)));
                        marks.put(id, new Proposal(change.id(), Proposal.Kind.NEW));
                        ids.add(id);
                    }
                }
                default -> {
                }
            }
        }

        // Then the arrows: those of a ghost follow it; the others have their own check and X.
        for (Draft.Change change : draft.changes()) {
            String id = node(change.id());
            switch (change.kind()) {
                case CREATE_CARD -> {
                    if (marks.containsKey(id)) {
                        for (Object dependency : change.list("dependencies")) {
                            String from = String.valueOf(dependency);
                            if (ids.contains(from) && !from.equals(id)) {
                                connections.add(new Edge(from, id));
                            }
                        }
                    }
                }
                case UPDATE_CARD, WRITE_NOTE -> {
                    Card card = here.get(change.text("card"));
                    if (card == null) {
                        continue;
                    }
                    if (marks.containsKey(id)) {
                        Set<String> after = new java.util.LinkedHashSet<>(card.dependencies());
                        change.list("removeDependencies").forEach(d -> after.remove(String.valueOf(d)));
                        change.list("addDependencies").forEach(d -> after.add(String.valueOf(d)));
                        after.stream().filter(ids::contains).filter(d -> !d.equals(card.id()))
                                .forEach(d -> connections.add(new Edge(d, id)));
                    } else {
                        for (Object dependency : change.list("addDependencies")) {
                            String from = String.valueOf(dependency);
                            if (ids.contains(from) && !reaches(connections, card.id(), from)) {
                                Edge edge = new Edge(from, card.id());
                                if (!connections.contains(edge)) {
                                    connections.add(edge);
                                }
                                edges.put(edge, change.id());
                            }
                        }
                        for (Object dependency : change.list("removeDependencies")) {
                            Edge edge = new Edge(String.valueOf(dependency), card.id());
                            if (connections.contains(edge)) {
                                edges.put(edge, change.id());
                            }
                        }
                    }
                }
                case CREATE_DECK -> {
                    if (marks.containsKey(id)) {
                        change.list("cards").stream().map(String::valueOf).filter(ids::contains)
                                .forEach(card -> links.add(new Edge(id, card)));
                    }
                }
                default -> {
                }
            }
        }
        // Ghosts are kept off any arrow that would close a cycle (the layout needs none).
        List<Edge> acyclic = new ArrayList<>();
        for (Edge edge : connections) {
            if (!reaches(acyclic, edge.target(), edge.source())) {
                acyclic.add(edge);
            }
        }
        return new Overlay(new TrackGraphBridge.View(new Graph(nodes, acyclic, links), cards), marks, edges);
    }

    private static boolean onlyArrows(Draft.Change change) {
        return ONLY_ARROWS.containsAll(change.fields().keySet());
    }

    /** Whether the arrows lead from one node to the other. */
    private static boolean reaches(List<Edge> connections, String from, String to) {
        return Dag.reaches(from, to, (String id) -> connections.stream()
                .filter(e -> e.source().equals(id)).map(Edge::target).toList());
    }

    /** The new version of a card that exists: the card as it is, with what the change sets. */
    private static CardData copy(String id, CardData original, Draft.Change change) {
        List<CardData.Task> tasks = new ArrayList<>(original.tasks());
        change.list("addTasks").forEach(task -> tasks.add(new CardData.Task(String.valueOf(task), false)));
        String title = change.text("title") != null ? change.text("title") : original.title();
        return new CardData(id, title, Palette.PROPOSAL, original.progress(), original.weight(), tasks,
                original.details(), false, original.showsProgress(), false, original.isFile(), original.look(),
                tasks.isEmpty() ? original.headline() : null, original.about());
    }
}

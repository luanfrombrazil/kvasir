package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.track.Connections;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A forma do Módulo no grafo (D-95): os cards de dentro como pontos, cada um na coluna da sua cadeia de pré-requisitos, e o que está em andamento. */
final class ContainerLook {

    private ContainerLook() {
    }

    /** The inner cards as dots, each in the column of its longest chain of prerequisites inside. */
    static Look.Container container(Track track, Card card, TrackGraphBridge.Context context) {
        Map<String, Card> inner = new LinkedHashMap<>();
        card.innerCards().forEach(c -> inner.put(c.id(), c));
        Map<String, Integer> columns = new java.util.HashMap<>();
        List<Look.Dot> dots = new ArrayList<>();
        int done = 0;
        List<String> order = new ArrayList<>(inner.keySet());
        Card current = current(track, inner.values(), columns, inner);
        for (Card c : inner.values()) {
            dots.add(new Look.Dot(TrackGraphBridge.color(track, c), Connections.column(c, inner, columns), c.title(), c == current));
            done += TrackGraphBridge.isDone(track, c) ? 1 : 0;
        }
        // The connections inside, so the preview draws the inner graph and not loose dots.
        List<Look.Link> links = new ArrayList<>();
        for (Card c : inner.values()) {
            for (String prerequisite : c.dependencies()) {
                int from = order.indexOf(prerequisite);
                if (from >= 0) {
                    links.add(new Look.Link(from, order.indexOf(c.id())));
                }
            }
        }
        // D-98: the expanded Módulo lists its own content, then everything its inner cards hold.
        List<Look.Section> sections = new ArrayList<>();
        List<Look.Item> own = new ArrayList<>(TrackGraphBridge.items(card));
        // A related line names the card it leads to, not this one: a click goes there.
        TrackGraphBridge.related(card, context).forEach(r -> own.add(new Look.Item(r.id(), -1, r.title(), r.reason(), false, "link")));
        sections.add(new Look.Section(null, null, own));
        for (Card c : inner.values()) {
            sections.add(new Look.Section(c.title(), TrackGraphBridge.color(track, c), TrackGraphBridge.items(c)));
        }
        return new Look.Container(dots, done, inner.size(), links, TrackGraphBridge.nextDate(card), sections);
    }

    /**
     * Where the work inside a Módulo is now: the first card in progress, along the chain; else the
     * first one that can be done; when every one is done, the last one along the chain, where the
     * work ended; when the rest wait, as in a Módulo still blocked, the first one not done along
     * the chain, where the work will begin.
     */
    private static Card current(Track track, java.util.Collection<Card> cards, Map<String, Integer> columns,
                                Map<String, Card> inner) {
        Card best = null;
        int bestRank = Integer.MAX_VALUE;
        for (Card c : cards) {
            var category = ExplorerOrder.category(track, c);
            int rank = category == io.github.luanfrombrazil.kvasir.track.StateOption.Category.IN_PROGRESS ? 0
                    : category == io.github.luanfrombrazil.kvasir.track.StateOption.Category.AVAILABLE ? 1 : -1;
            if (rank < 0) {
                continue;
            }
            int order = rank * 100_000 + Connections.column(c, inner, columns);
            if (order < bestRank) {
                bestRank = order;
                best = c;
            }
        }
        if (best != null || cards.isEmpty()) {
            return best;
        }
        if (cards.stream().allMatch(c -> TrackGraphBridge.isDone(track, c))) {
            int lastColumn = -1;
            for (Card c : cards) {
                int column = Connections.column(c, inner, columns);
                if (column >= lastColumn) {
                    lastColumn = column;
                    best = c;
                }
            }
            return best;
        }
        int firstColumn = Integer.MAX_VALUE;
        for (Card c : cards) {
            int column = Connections.column(c, inner, columns);
            if (!TrackGraphBridge.isDone(track, c) && column < firstColumn) {
                firstColumn = column;
                best = c;
            }
        }
        return best;
    }
}

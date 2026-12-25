package io.github.luanfrombrazil.kvasir.track;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.dag.Dag;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The dependency connections among the cards of one level of a graph. */
public final class Connections {

    private Connections() {
    }

    /** False for a card onto itself, a repeated connection, or one that would close a cycle (D-52). */
    public static boolean canConnect(List<Card> level, Card prerequisite, Card dependent) {
        Map<String, Card> byId = index(level);
        return prerequisite != dependent
                && !dependent.dependencies().contains(prerequisite.id())
                && !Dag.reaches(prerequisite, dependent, (Card card) -> card.dependencies().stream()
                        .map(byId::get).filter(c -> c != null).toList());
    }

    /**
     * The column of a card in its level: the longest chain of prerequisites before it, counting
     * only the cards of the level; a loop counts once. "known" keeps the columns already found.
     */
    public static int column(Card card, Map<String, Card> level, Map<String, Integer> known) {
        return Dag.depth(card.id(), (String id) -> level.get(id).dependencies().stream()
                .filter(level::containsKey).toList(), known);
    }

    /** The first connection releases the fixed point; the layout arranges the two cards from then on. */
    public static void connect(List<Card> level, Card prerequisite, Card dependent) {
        if (!canConnect(level, prerequisite, dependent)) {
            throw new IllegalArgumentException("Invalid connection: " + prerequisite.id() + " -> " + dependent.id());
        }
        dependent.dependencies().add(prerequisite.id());
        prerequisite.setFixedPoint(null);
        dependent.setFixedPoint(null);
    }

    public static void disconnect(Card prerequisite, Card dependent) {
        dependent.dependencies().remove(prerequisite.id());
    }

    /**
     * Takes a card out of the chain: its prerequisites pass to its dependents, so removing
     * Calculus II makes Calculus I a prerequisite of Calculus III (D-51).
     */
    public static void removeKeepingChain(List<Card> level, Card card) {
        for (Card other : level) {
            if (other.dependencies().remove(card.id())) {
                other.dependencies().addAll(card.dependencies());
            }
        }
        card.dependencies().clear();
    }

    private static Map<String, Card> index(List<Card> level) {
        Map<String, Card> byId = new HashMap<>();
        level.forEach(card -> byId.put(card.id(), card));
        return byId;
    }
}

package io.github.luanfrombrazil.kvasir.card;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/**
 * Going down a level of cards and every inner graph in it, written once. Each card comes before
 * the cards inside it, in the order of the level.
 */
public final class CardTree {

    private CardTree() {
    }

    /** A card and the card whose inner graph holds it; parent is null on the first level. */
    public record Found(Card parent, Card card) {
    }

    /** Every card of the level and of the inner graphs, each before its inner cards. */
    public static Stream<Card> stream(List<Card> level) {
        return level.stream().flatMap(card -> Stream.concat(Stream.of(card), stream(card.innerCards())));
    }

    /** The cards of {@link #stream} in a new list, safe to change the cards while going through it. */
    public static List<Card> all(List<Card> level) {
        List<Card> all = new ArrayList<>();
        walk(level, (parent, card) -> all.add(card));
        return all;
    }

    /** Hands each card with the card that holds it (null on the first level), each before its inner cards. */
    public static void walk(List<Card> level, BiConsumer<Card, Card> visit) {
        walk(level, null, visit);
    }

    private static void walk(List<Card> level, Card parent, BiConsumer<Card, Card> visit) {
        for (Card card : level) {
            visit.accept(parent, card);
            walk(card.innerCards(), card, visit);
        }
    }

    /** The first card with this id, at any depth, with the card that holds it. */
    public static Optional<Found> find(List<Card> level, String id) {
        return Optional.ofNullable(find(level, null, id));
    }

    private static Found find(List<Card> level, Card parent, String id) {
        for (Card card : level) {
            if (card.id().equals(id)) {
                return new Found(parent, card);
            }
            Found inner = find(card.innerCards(), card, id);
            if (inner != null) {
                return inner;
            }
        }
        return null;
    }

    /** How many cards there are at every depth. */
    public static int count(List<Card> level) {
        int count = 0;
        for (Card card : level) {
            count += 1 + count(card.innerCards());
        }
        return count;
    }
}

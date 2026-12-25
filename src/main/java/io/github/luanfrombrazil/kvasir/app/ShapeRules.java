package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.property.VideosProperty;

import java.util.Collection;

/**
 * Which shapes a card may take (D-105, D-111): a shape is offered only when the card has what the
 * shape shows. The menus, the card editor and the change of type all ask here.
 * <ul>
 *     <li>A card with an inner graph is a Módulo, and nothing else.</li>
 *     <li>Vídeo shows the thumbnail and the play of a video: only a card with a video.</li>
 *     <li>Projeto shows a repository of GitHub: only a card with one (D-109).</li>
 *     <li>Módulo, Assunto, Atividade and Nota show what any card has (the title, the note, the
 *     state, the tasks and dates it may still get), so they are always offered.</li>
 * </ul>
 */
final class ShapeRules {

    private ShapeRules() {
    }

    static boolean allowed(Card card, CardShape shape) {
        if (!card.innerCards().isEmpty()) {
            return shape == CardShape.CONTAINER;
        }
        return switch (shape) {
            case VIDEO -> hasVideo(card);
            case PROJECT -> hasRepository(card);
            default -> true;
        };
    }

    /** For several cards: only what is allowed for every one of them. */
    static boolean allowed(Collection<Card> cards, CardShape shape) {
        return !cards.isEmpty() && cards.stream().allMatch(card -> allowed(card, shape));
    }

    /** The shape that only a card with that kind of property may have; null when every shape may go without it. */
    static CardShape needing(io.github.luanfrombrazil.kvasir.property.PropertyKind<?> kind) {
        if (kind == io.github.luanfrombrazil.kvasir.property.PropertyKind.VIDEOS) {
            return CardShape.VIDEO;
        }
        return kind == io.github.luanfrombrazil.kvasir.property.PropertyKind.REPOSITORY ? CardShape.PROJECT : null;
    }

    static boolean hasVideo(Card card) {
        return card.property(VideosProperty.class).map(p -> !p.videos().isEmpty()).orElse(false);
    }

    static boolean hasRepository(Card card) {
        return card.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class).isPresent();
    }
}

package io.github.luanfrombrazil.secondbrain.deck;

import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * The Flashcards module (5.11, D-115): the decks of the vault, as a list or as covers. Each deck
 * is an object of its own, linked to one or more cards, and is studied as in Anki.
 */
public final class DeckListView extends VBox {

    private final Label title = new Label("Flashcards");

    public DeckListView() {
        getStyleClass().add("deck-list");
        title.getStyleClass().add("deck-list-title");
        getChildren().add(title);
    }
}

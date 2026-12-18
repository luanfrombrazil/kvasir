package io.github.luanfrombrazil.kvasir.kanban;

/** Receives what the user does on the board, so the board does not need to know where data lives. */
public interface KanbanEditor {

    /** A card dropped on a column: it takes that column's value; a null column takes the value away. */
    void moveCard(String cardId, String columnId);

    /** The + of a column: a new card that already has the column's value. */
    void createCardIn(String columnId);

    /** A single click on a card. */
    void cardSelected(String cardId);

    /** Opens the card's editor. */
    void openCard(String cardId);

    /** A double click on a card, or Enter on the selected one: the card and its note open, as in the graph. */
    void editCard(String cardId);

    /** A right click on a card: its menu (menus de contexto, 5.1). */
    default void cardMenu(String cardId, double screenX, double screenY) {
    }
}

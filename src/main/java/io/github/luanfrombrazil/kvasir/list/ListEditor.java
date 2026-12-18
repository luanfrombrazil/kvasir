package io.github.luanfrombrazil.kvasir.list;

import java.util.List;

/** Receives what the user does on the list, so the list does not need to know where data lives. */
public interface ListEditor {

    /** A single click on a line. */
    void cardSelected(String cardId);

    /** A double click on a line, or Enter on the selected one: the card and its note open. */
    void editCard(String cardId);

    /** Novo card, under the last line. */
    void createCard();

    /** The columns shown, in their order, after the user moved, showed or hid one. */
    void columnsChanged(List<String> columns);

    /** A click on a heading: the column it sorts by, and whether downwards; null for none. */
    void sortChanged(String column, boolean descending);

    /** A right click on a row: the menu of its card (menus de contexto, 6). */
    default void cardMenu(String cardId, double screenX, double screenY) {
    }
}

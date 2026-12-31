package io.github.luanfrombrazil.kvasir.graph.view;

/** Receives what the user does on the canvas, so the graph does not need to know where data lives. */
public interface GraphEditor {

    /** Novo › Card in the menu of a right click on empty space (D-99). */
    void createCardAt(double worldX, double worldY, double screenX, double screenY);

    /** Novo › one of the kinds below: the same as Card, but the new card starts as that kind. */
    default void createCardAt(double worldX, double worldY, double screenX, double screenY, String kindId) {
        createCardAt(worldX, worldY, screenX, screenY);
    }

    /** The kinds of card offered under Novo after Card, by id, in order, with their names. */
    default java.util.Map<String, String> cardKinds() {
        return java.util.Map.of();
    }

    /** The icon of each kind, by id, one of the names of {@code Icons}. */
    default java.util.Map<String, String> cardKindIcons() {
        return java.util.Map.of();
    }

    /** A drag from one card to another: the source becomes a prerequisite of the target. */
    void connect(String sourceId, String targetId);

    /** A single click: on a card, or on empty space when the id is null. */
    void cardSelected(String id);

    /** A click on a ghost card suggested from a heading of that card's note. */
    void ghostClicked(String cardId, String title, double screenX, double screenY);

    /** A click on the X of a ghost card: the suggestion goes away and does not come back. */
    default void ghostDismissed(String cardId, String title) {
    }

    /** A click on a ghost post-it: a note of the reader that the card's note links to with \nota{…}. */
    default void noteGhostClicked(String cardId, String noteId, String title, double screenX, double screenY) {
    }

    /** A click on the X of a ghost post-it: it goes away and does not come back. */
    default void noteGhostDismissed(String cardId, String noteId) {
    }

    /** A click on a file shown next to a card. */
    void elementClicked(String elementId);

    /** Files from the computer dropped on the canvas; the card is null on empty space, at that world point. */
    void filesDropped(String cardId, java.util.List<java.nio.file.Path> files, double worldX, double worldY);

    /** Opens the card's editor. */
    void openCard(String id);

    /**
     * Two slow clicks on a card, as on a folder in Windows: its title is edited right there.
     *
     * @param x     the left of the title, in the graph's own coordinates
     * @param y     the middle of the title
     * @param width the room of the title
     */
    default void renameCard(String id, double x, double y, double width) {
    }

    /** A double click on a card: its editor and, for a card with a note, the note to write in. */
    default void editCard(String id) {
        openCard(id);
    }

    /** Excluir on the right click menu of a card. */
    default void deleteCard(String id) {
    }

    /** A click on the checkbox of the task at that index of the card's checklist. */
    default void taskToggled(String cardId, int index) {
    }

    /** A click on the check of a card: it is marked done, or no longer. */
    /** + Nova subtarefa on the open Atividade: the card's editor, with the keyboard in its field. */
    default void addTaskAsked(String cardId) {
        openCard(cardId);
    }

    default void doneToggled(String cardId) {
    }

    /** Ctrl and a click changed the set of selected cards. */
    default void selectionChanged(java.util.Set<String> ids) {
    }

    /** Criar or Abrir grafo interno in the card menu: shows its inner graph, empty when it had none. */
    default void openInnerGraph(String cardId) {
    }

    /** A video or a book of the card was opened from it: a card without tasks is started. */
    default void cardUsed(String cardId) {
    }

    /** A click on a line of the open card that leads somewhere, such as a video: it opens in the browser. */
    default void openLink(String url) {
    }

    /** A dot at the foot of the expanded Nota: the note takes the color at that index of the note colors. */
    default void noteColorChosen(String cardId, int index) {
    }

    /**
     * The menu of a right click on a card, made by whoever edits the graph.
     *
     * @param selection the cards the menu acts on, the clicked one among them
     * @return false to show the graph's own small menu
     */
    default boolean cardMenu(String id, java.util.Set<String> selection, double screenX, double screenY) {
        return false;
    }

    /** The same for the empty space; false to show the graph's own Novo. */
    /** The menu of an arrow (connection) or of a dashed link (not a connection); false shows the space menu. */
    default boolean edgeMenu(boolean connection, String sourceId, String targetId, double screenX, double screenY) {
        return false;
    }

    default boolean spaceMenu(double worldX, double worldY, double x, double y, double screenX, double screenY) {
        return false;
    }

    /** A card dragged sideways and dropped in a column it is allowed to take (D-83). */
    default void columnChosen(String cardId, int column) {
    }

    /** The check (accept) or the X (refuse) of proposals of the AI, by change (M-16, M-20). */
    default void proposalsAnswered(java.util.List<String> changeIds, boolean accept) {
    }
}

package io.github.luanfrombrazil.kvasir.graph.view;

/**
 * What the AI proposed for a node of the graph (M-15 to M-18), drawn teal with a check and an X:
 * a new card (a ghost), the new version of a card beside it (a ghost too), or a card to delete
 * (the card itself, hatched).
 *
 * @param changeId the proposal the check accepts and the X refuses
 */
public record Proposal(String changeId, Kind kind) {

    public enum Kind { NEW, CHANGE, DELETE }

    /** The id of the controls of a proposed arrow between two cards that exist (M-19). */
    public static final String EDGE = "proposal-edge:";

    /** Whether the node is a ghost, drawn in place of a card that does not exist yet. */
    public boolean ghost() {
        return kind != Kind.DELETE;
    }
}

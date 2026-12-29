package io.github.luanfrombrazil.kvasir.graph.view;

/**
 * What the AI proposed for a node of the graph (M-15 to M-18), drawn teal with a check and an X:
 * a new card (a ghost), the new version of a card beside it (a ghost too), or a card to delete
 * (the card itself, hatched).
 *
 * @param changeId the proposal the check accepts and the X refuses
 */
public record Proposal(String changeId, Kind kind, boolean author) {

    /** A proposal of the AI, teal. */
    public Proposal(String changeId, Kind kind) {
        this(changeId, kind, false);
    }

    /** The id of a suggestion of the author of a track (G-4), drawn orange: its key after this. */
    public static final String AUTHOR = "author:";

    /** Teal for the AI, orange for the author of the track. */
    public javafx.scene.paint.Color color() {
        return author ? io.github.luanfrombrazil.kvasir.ui.Palette.AUTHOR : io.github.luanfrombrazil.kvasir.ui.Palette.PROPOSAL;
    }

    public javafx.scene.paint.Color tint() {
        return author ? io.github.luanfrombrazil.kvasir.ui.Palette.AUTHOR_TINT : io.github.luanfrombrazil.kvasir.ui.Palette.PROPOSAL_TINT;
    }

    public enum Kind { NEW, CHANGE, DELETE }

    /** The id of the controls of a proposed arrow between two cards that exist (M-19). */
    public static final String EDGE = "proposal-edge:";

    /** Whether the node is a ghost, drawn in place of a card that does not exist yet. */
    public boolean ghost() {
        return kind != Kind.DELETE;
    }
}

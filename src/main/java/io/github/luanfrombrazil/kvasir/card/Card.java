package io.github.luanfrombrazil.kvasir.card;

import io.github.luanfrombrazil.kvasir.property.Property;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** A note in a track. Holds only data; how it looks belongs to each visualization. */
public final class Card {

    private final String id;
    private String title;
    private String notePath;
    private final List<Property> properties = new ArrayList<>();
    private final Set<String> dependencies = new LinkedHashSet<>();
    private final Set<String> links = new LinkedHashSet<>();
    private final List<Card> innerCards = new ArrayList<>();
    private double[] fixedPoint;
    private Integer column;
    private java.time.LocalDateTime captured;
    private final Set<String> refusedSections = new LinkedHashSet<>();
    private NoteColor noteColor;
    private CardShape shape;
    private NoteTape tape;
    private double tapeAngle;

    public Card(String id, String title, String notePath) {
        this.id = id;
        this.title = title;
        this.notePath = notePath;
    }

    /**
     * Becomes the version of itself read again from disk, keeping its own object for whoever holds
     * it (the level open, the undo, a note). The inner cards are left to the caller, who knows which
     * of them are kept.
     */
    public void takeFrom(Card fresh) {
        title = fresh.title;
        notePath = fresh.notePath;
        properties.clear();
        properties.addAll(fresh.properties);
        dependencies.clear();
        dependencies.addAll(fresh.dependencies);
        links.clear();
        links.addAll(fresh.links);
        fixedPoint = fresh.fixedPoint;
        column = fresh.column;
        captured = fresh.captured;
        refusedSections.clear();
        refusedSections.addAll(fresh.refusedSections);
        noteColor = fresh.noteColor;
        shape = fresh.shape;
        tape = fresh.tape;
        tapeAngle = fresh.tapeAngle;
    }

    public <P extends Property> Optional<P> property(Class<P> type) {
        return properties.stream().filter(type::isInstance).map(type::cast).findFirst();
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String notePath() {
        return notePath;
    }

    public void setNotePath(String notePath) {
        this.notePath = notePath;
    }

    public List<Property> properties() {
        return properties;
    }

    /** The ids of the cards this one depends on. The connection is stored on the dependent (D-53). */
    public Set<String> dependencies() {
        return dependencies;
    }

    /** The ids of the elements linked by hand from this card. */
    public Set<String> links() {
        return links;
    }

    /** The cards of the inner graph. */
    public List<Card> innerCards() {
        return innerCards;
    }

    /** Where a loose card was created, as {x, y}, or null. */
    public double[] fixedPoint() {
        return fixedPoint;
    }

    /** Headings whose ghost card the user refused, so the suggestion does not come back. */
    public Set<String> refusedSections() {
        return refusedSections;
    }

    public void setFixedPoint(double[] fixedPoint) {
        this.fixedPoint = fixedPoint;
    }

    /**
     * How the card is drawn (D-105): its own, given by its type when the type is chosen and
     * changed on this card alone; null for a card that never had one, drawn as a topic.
     */
    public CardShape shape() {
        return shape;
    }

    public void setShape(CardShape shape) {
        this.shape = shape;
    }

    /** The color chosen for a note-shaped card, or null for grey. */
    public NoteColor noteColor() {
        return noteColor;
    }

    public void setNoteColor(NoteColor noteColor) {
        this.noteColor = noteColor;
    }

    /** When it was captured into the inbox, or null for a card made in a track. */
    public java.time.LocalDateTime captured() {
        return captured;
    }

    public void setCaptured(java.time.LocalDateTime captured) {
        this.captured = captured;
    }

    /** The tape drawn when the card was created; a card from before that gets one from its id. */
    public NoteTape tape() {
        return tape != null ? tape : NoteTape.forId(id);
    }

    /** Whether the tape was drawn and stored, rather than taken from the id. */
    public boolean hasStoredTape() {
        return tape != null;
    }

    /** The tape's tilt, in degrees. */
    public double tapeAngle() {
        return tapeAngle;
    }

    public void setTape(NoteTape tape, double angle) {
        this.tape = tape;
        this.tapeAngle = angle;
    }

    /** The column the user chose in the dependency layout (D-83), or null when the layout picks it. */
    public Integer column() {
        return column;
    }

    public void setColumn(Integer column) {
        this.column = column;
    }
}

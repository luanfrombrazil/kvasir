package io.github.luanfrombrazil.kvasir.track;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A root graph of cards, with its own states, types and color. Inner graphs are not tracks (D-54). */
public final class Track {

    public static final String DEFAULT_PREAMBLE = "\\documentclass{article}\n\\usepackage{amsmath}\n\\usepackage{hyperref}\n";

    private final String id;
    private String name;
    private String color;
    private final String folder;
    private String preamble = DEFAULT_PREAMBLE;
    private final List<StateOption> states = new ArrayList<>();
    private final List<Selection> selections = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private Display display;
    /** Whether the AI of the MCP server may see this track (M-3); off until the user turns it on. */
    private boolean aiVisible;
    /** The format of the notes of new cards, "md" or "tex"; null follows the app's default. */
    private String noteFormat;
    private final java.util.Map<String, Object> views = new java.util.LinkedHashMap<>();

    /**
     * How the graph of this track is shown: its layout, its backdrop and what it draws, by name, so
     * each track keeps its own (dependency in one, forces in another). Null fields take the defaults
     * of the settings.
     */
    public record Display(String layout, String backdrop, Boolean connections, Boolean links) {

        public static final Display NONE = new Display(null, null, null, null);

        public Display withLayout(String layout) {
            return new Display(layout, backdrop, connections, links);
        }

        public Display withBackdrop(String backdrop) {
            return new Display(layout, backdrop, connections, links);
        }

        public Display withConnections(Boolean connections) {
            return new Display(layout, backdrop, connections, links);
        }

        public Display withLinks(Boolean links) {
            return new Display(layout, backdrop, connections, links);
        }

        /** What is chosen, as it is written in the track's file and in the settings; nothing for what is not. */
        public java.util.Map<String, Object> toData() {
            java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
            if (layout != null) {
                data.put("layout", layout);
            }
            if (backdrop != null) {
                data.put("backdrop", backdrop);
            }
            if (connections != null) {
                data.put("connections", connections);
            }
            if (links != null) {
                data.put("links", links);
            }
            return data;
        }

        /** The other way; a value of the wrong kind counts as not chosen. */
        public static Display fromData(java.util.Map<?, ?> data) {
            return new Display(data.get("layout") instanceof String layout ? layout : null,
                    data.get("backdrop") instanceof String backdrop ? backdrop : null,
                    data.get("connections") instanceof Boolean connections ? connections : null,
                    data.get("links") instanceof Boolean links ? links : null);
        }
    }

    public Track(String id, String name, String color, String folder) {
        this.id = id;
        this.name = name;
        this.color = color;
        this.folder = folder;
    }

    /** Automatic changes use the first option of the category, in the user's order (D-44). */
    public Optional<StateOption> firstOption(StateOption.Category category) {
        return states.stream().filter(s -> s.category() == category).findFirst();
    }

    public Optional<StateOption> option(String optionId) {
        return states.stream().filter(s -> s.id().equals(optionId)).findFirst();
    }

    /**
     * Becomes the version of itself read again from disk, keeping its own object and those of its
     * cards still there, so the level open, the undo and an open note go on with them.
     */
    public void takeFrom(Track fresh) {
        name = fresh.name;
        color = fresh.color;
        preamble = fresh.preamble;
        states.clear();
        states.addAll(fresh.states);
        selections.clear();
        selections.addAll(fresh.selections);
        display = fresh.display;
        aiVisible = fresh.aiVisible;
        noteFormat = fresh.noteFormat;
        views.clear();
        views.putAll(fresh.views);
        Map<String, Card> mine = new HashMap<>();
        CardTree.walk(cards, (parent, card) -> mine.put(card.id(), card));
        List<Card> now = fresh.cards.stream().map(card -> kept(card, mine)).toList();
        cards.clear();
        cards.addAll(now);
    }

    /** The card as read again, in the object it had; taken out once used, so an id twice stays two cards. */
    private static Card kept(Card fresh, Map<String, Card> mine) {
        List<Card> inner = fresh.innerCards().stream().map(card -> kept(card, mine)).toList();
        Card card = mine.remove(fresh.id());
        if (card == null) {
            card = fresh;
        } else {
            card.takeFrom(fresh);
        }
        card.innerCards().clear();
        card.innerCards().addAll(inner);
        return card;
    }

    public String id() {
        return id;
    }

    public String noteFormat() {
        return noteFormat;
    }

    public void setNoteFormat(String format) {
        noteFormat = "md".equals(format) || "tex".equals(format) ? format : null;
    }

    public boolean aiVisible() {
        return aiVisible;
    }

    public void setAiVisible(boolean visible) {
        aiVisible = visible;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String color() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    /** The track's folder, relative to the vault. */
    public String folder() {
        return folder;
    }

    /** The start of every new note of this track (D-55). */
    public String preamble() {
        return preamble;
    }

    public void setPreamble(String preamble) {
        this.preamble = preamble;
    }

    public List<StateOption> states() {
        return states;
    }

    public List<Selection> selections() {
        return selections;
    }

    /** The track's own display, never null: {@link Display#NONE} when it has none yet. */
    public Display display() {
        return display == null ? Display.NONE : display;
    }

    public void setDisplay(Display display) {
        this.display = display;
    }

    /**
     * The saved views of the track, by module (graph, kanban, list), each with its filter and its
     * own choices. Kept as plain data: the modules read and write their part.
     */
    public java.util.Map<String, Object> views() {
        return views;
    }

    public List<Card> cards() {
        return cards;
    }
}

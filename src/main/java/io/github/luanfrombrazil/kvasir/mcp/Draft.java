package io.github.luanfrombrazil.kvasir.mcp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The draft of the AI (M-2): what it proposed and the user has not accepted nor refused yet.
 * Nothing of it is in the vault until accepted. A card it creates is named by the id of its
 * change ("draft:…") by later changes, as the parent or a dependency of another one.
 */
public final class Draft {

    /** The prefix that names a card still in the draft. */
    public static final String REFERENCE = "draft:";

    public enum Kind {
        /** A new card, with its note, state, shape, dependencies, dates and tasks. */
        CREATE_CARD,
        /** New title, state, dependencies, dates or tasks of a card. */
        UPDATE_CARD,
        /** The whole text of a card's note. */
        WRITE_NOTE,
        /** A card to delete with its note (M-9); shown struck through until accepted. */
        DELETE_CARD,
        /** A new state of a track. */
        CREATE_STATE,
        /** A new deck, linked to cards, with its flashcards. */
        CREATE_DECK,
        /** A deck to delete (M-9). */
        DELETE_DECK,
        /** New flashcards in a deck that exists (M-21), accepted or refused one by one. */
        ADD_FLASHCARDS
    }

    /**
     * One change: its id, what it is, its fields as the tools gave them, and the track it is in.
     * The user may change the fields before accepting it (M-8).
     */
    public record Change(String id, Kind kind, String trackId, Map<String, Object> fields) {

        public Change {
            Objects.requireNonNull(kind);
            fields = new LinkedHashMap<>(fields);
        }

        public static Change of(Kind kind, String trackId, Map<String, Object> fields) {
            return new Change(UUID.randomUUID().toString().substring(0, 8), kind, trackId, fields);
        }

        public String text(String key) {
            return fields.get(key) instanceof String s && !s.isBlank() ? s.strip() : null;
        }

        @SuppressWarnings("unchecked")
        public List<Object> list(String key) {
            return fields.get(key) instanceof List<?> l ? (List<Object>) l : List.of();
        }

        public Change with(String key, Object value) {
            Map<String, Object> changed = new LinkedHashMap<>(fields);
            if (value == null) {
                changed.remove(key);
            } else {
                changed.put(key, value);
            }
            return new Change(id, kind, trackId, changed);
        }

        public Map<String, Object> toData() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", id);
            data.put("kind", kind.name());
            if (trackId != null) {
                data.put("track", trackId);
            }
            data.put("fields", fields);
            return data;
        }

        static Change of(Map<?, ?> data) {
            Map<String, Object> fields = new LinkedHashMap<>();
            if (data.get("fields") instanceof Map<?, ?> map) {
                map.forEach((key, value) -> fields.put(String.valueOf(key), value));
            }
            return new Change(String.valueOf(data.get("id")), Kind.valueOf(String.valueOf(data.get("kind"))),
                    data.get("track") instanceof String t ? t : null, fields);
        }

        /** One line for the bar of the draft, in the user's words. */
        public String describe() {
            return switch (kind) {
                case CREATE_CARD -> "Novo card: " + Objects.requireNonNullElse(text("title"), "(sem título)");
                case UPDATE_CARD -> "Mudar card: " + Objects.requireNonNullElse(text("cardTitle"), text("card"));
                case WRITE_NOTE -> "Escrever a nota de " + Objects.requireNonNullElse(text("cardTitle"), text("card"));
                case DELETE_CARD -> "Excluir o card " + Objects.requireNonNullElse(text("cardTitle"), text("card"));
                case CREATE_STATE -> "Novo estado: " + text("name");
                case CREATE_DECK -> "Novo baralho: " + text("name") + " (" + list("flashcards").size() + " flashcards)";
                case DELETE_DECK -> "Excluir o baralho " + Objects.requireNonNullElse(text("deckName"), text("deck"));
                case ADD_FLASHCARDS -> list("flashcards").size() + " flashcards em " + Objects.requireNonNullElse(text("deckName"), text("deck"));
            };
        }

        public boolean deletion() {
            return kind == Kind.DELETE_CARD || kind == Kind.DELETE_DECK;
        }
    }

    private final List<Change> changes = new ArrayList<>();

    public List<Change> changes() {
        return List.copyOf(changes);
    }

    public boolean isEmpty() {
        return changes.isEmpty();
    }

    public void add(Change change) {
        changes.add(change);
    }

    public Change find(String id) {
        return changes.stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
    }

    /** Puts an edited change in the place of the one with its id. */
    public void replace(Change change) {
        for (int i = 0; i < changes.size(); i++) {
            if (changes.get(i).id().equals(change.id())) {
                changes.set(i, change);
                return;
            }
        }
    }

    /**
     * Takes a change out, with those that depend on it: a card refused takes away the changes
     * that would put things in it or name it.
     */
    public List<Change> remove(String id) {
        List<Change> removed = new ArrayList<>();
        java.util.ArrayDeque<String> pending = new java.util.ArrayDeque<>(List.of(id));
        while (!pending.isEmpty()) {
            String next = pending.pop();
            for (Change change : List.copyOf(changes)) {
                if (change.id().equals(next) || mentions(change, REFERENCE + next)) {
                    changes.remove(change);
                    removed.add(change);
                    if (!change.id().equals(next)) {
                        pending.push(change.id());
                    }
                }
            }
        }
        return removed;
    }

    /** Takes out only this change; with cascade, also those that name it. */
    public List<Change> remove(String id, boolean cascade) {
        if (cascade) {
            return remove(id);
        }
        Change change = find(id);
        if (change == null) {
            return List.of();
        }
        changes.remove(change);
        return List.of(change);
    }

    /** Takes out the changes that name this reference, as when what it names could not be made. */
    public List<Change> removeMentioning(String reference) {
        List<Change> removed = new ArrayList<>();
        for (Change change : List.copyOf(changes)) {
            if (changes.contains(change) && mentions(change, reference)) {
                removed.addAll(remove(change.id()));
            }
        }
        return removed;
    }

    /** Once a card or a state of the draft is made, the other changes name it by its real id. */
    public void rename(String reference, String id) {
        for (int i = 0; i < changes.size(); i++) {
            Change change = changes.get(i);
            Map<String, Object> fields = new LinkedHashMap<>();
            boolean changed = false;
            for (Map.Entry<String, Object> entry : change.fields().entrySet()) {
                Object value = entry.getValue();
                if (reference.equals(value)) {
                    value = id;
                    changed = true;
                } else if (value instanceof List<?> list && list.contains(reference)) {
                    value = list.stream().map(v -> reference.equals(v) ? id : v).toList();
                    changed = true;
                }
                fields.put(entry.getKey(), value);
            }
            if (changed) {
                changes.set(i, new Change(change.id(), change.kind(), change.trackId(), fields));
            }
        }
    }

    public void clear() {
        changes.clear();
    }

    private static boolean mentions(Change change, String reference) {
        for (Object value : change.fields().values()) {
            if (reference.equals(value) || value instanceof List<?> list && list.contains(reference)) {
                return true;
            }
        }
        return false;
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", 1);
        data.put("changes", changes.stream().map(Change::toData).toList());
        return data;
    }

    public static Draft of(Map<String, Object> data) {
        Draft draft = new Draft();
        if (data != null && data.get("changes") instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    try {
                        draft.add(Change.of(map));
                    } catch (IllegalArgumentException unknown) {
                        // A kind of a later version: left out.
                    }
                }
            }
        }
        return draft;
    }
}

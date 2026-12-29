package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.property.TextProperty;
import io.github.luanfrombrazil.kvasir.property.VideosProperty;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a card of each type may get from the AI (M-28): only what the type shows, so nothing it
 * proposes ends up out of sight (tasks in a Vídeo, a state in a Projeto). The free text goes in
 * every type. And the card a proposal would make, to draw its ghost as the real one (M-22).
 */
public final class ProposedCard {

    /** The properties a type shows, besides the title, the connections and the free text. */
    public enum Field { STATE, DATES, TASKS, BIBLIOGRAPHY, VIDEOS, NOTE, COLOR, REPOSITORY }

    /** The name of the free text, as the card editor writes it. */
    public static final String TEXT = "Texto";
    /** The key of a work of the bibliography that is not in the Biblioteca: it shows as a ghost (M-33). */
    public static final String OUTSIDE = "fora-da-biblioteca/";

    private ProposedCard() {
    }

    public static Set<Field> fields(CardShape shape) {
        return switch (shape == null ? CardShape.TOPIC : shape) {
            case CONTAINER -> EnumSet.of(Field.STATE, Field.DATES, Field.TASKS, Field.BIBLIOGRAPHY, Field.VIDEOS);
            case TOPIC, TASK -> EnumSet.of(Field.STATE, Field.DATES, Field.TASKS, Field.BIBLIOGRAPHY, Field.VIDEOS, Field.NOTE);
            case VIDEO -> EnumSet.of(Field.STATE, Field.DATES, Field.BIBLIOGRAPHY, Field.VIDEOS);
            case NOTE -> EnumSet.of(Field.NOTE, Field.COLOR);
            case PROJECT -> EnumSet.of(Field.TASKS, Field.REPOSITORY);
        };
    }

    /** The field a key of a change fills, or null for the title, the connections and the text. */
    static Field field(String key) {
        return switch (key) {
            case "state" -> Field.STATE;
            case "dates", "addDates" -> Field.DATES;
            case "tasks", "addTasks" -> Field.TASKS;
            case "bibliography", "addBibliography" -> Field.BIBLIOGRAPHY;
            case "videos", "addVideos" -> Field.VIDEOS;
            case "note", "format" -> Field.NOTE;
            case "color" -> Field.COLOR;
            case "repository" -> Field.REPOSITORY;
            default -> null;
        };
    }

    /** The note the proposal brings, or none: the text the ghost of a Nota shows. */
    public static String note(Draft.Change change) {
        return change.fields().get("note") instanceof String note ? note : "";
    }

    /** How the type is called in the app, for the errors the AI reads. */
    static String name(CardShape shape) {
        return (shape == null ? CardShape.TOPIC : shape).title();
    }

    public static CardShape shape(Draft.Change change) {
        return change.text("shape") == null ? CardShape.TOPIC : CardShape.fromKey(change.text("shape"));
    }

    /** The works of a change, as the card keeps them. */
    static List<BibliographyProperty.Work> works(List<Object> items) {
        List<BibliographyProperty.Work> works = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof Map<?, ?> map && map.get("key") instanceof String key) {
                String title = map.get("title") instanceof String t ? t : key;
                String author = map.get("author") instanceof String a && !a.isBlank() ? a : null;
                works.add(new BibliographyProperty.Work(key, title, author, Boolean.TRUE.equals(map.get("main"))));
            }
        }
        return works;
    }

    /**
     * The card the proposal would make, out of any track: its type, its properties and, for a
     * Módulo, the proposed cards inside it. The state of a state still proposed is left out.
     */
    public static Card preview(Draft draft, Draft.Change change) {
        return preview(draft, change, 0);
    }

    private static Card preview(Draft draft, Draft.Change change, int depth) {
        String format = "md".equals(change.text("format")) ? ".md" : ".tex";
        Card card = new Card(Draft.REFERENCE + change.id(), String.valueOf(change.fields().getOrDefault("title", "")),
                "proposta" + format);
        for (Object dependency : change.list("dependencies")) {
            card.dependencies().add(String.valueOf(dependency));
        }
        CardShape shape = shape(change);
        card.setShape(shape);
        properties(change, false).forEach(card.properties()::add);
        if (change.text("color") != null) {
            card.setNoteColor(NoteColor.fromKey(change.text("color")));
        }
        if (depth < 8) {
            for (Draft.Change inner : draft.changes()) {
                if (inner.kind() == Draft.Kind.CREATE_CARD && card.id().equals(inner.text("parent"))) {
                    card.innerCards().add(preview(draft, inner, depth + 1));
                }
            }
        }
        return card;
    }

    /**
     * The properties of a proposed card. When accepting, the state, the dates and the tasks go
     * through the editor's own steps, so only the rest is given here.
     */
    public static List<Property> properties(Draft.Change change, boolean accepting) {
        List<Property> properties = new ArrayList<>();
        String state = change.text("state");
        if (!accepting && state != null && !state.startsWith(Draft.REFERENCE)) {
            properties.add(new StateProperty(state));
        }
        if (!accepting && !change.list("tasks").isEmpty()) {
            TasksProperty tasks = new TasksProperty();
            change.list("tasks").forEach(task -> tasks.add(String.valueOf(task)));
            properties.add(tasks);
        }
        if (!accepting) {
            properties.addAll(DraftApplier.dates(change.list("dates")));
        }
        if (!change.list("videos").isEmpty()) {
            VideosProperty videos = new VideosProperty();
            change.list("videos").forEach(url -> videos.add(String.valueOf(url)));
            properties.add(videos);
        }
        if (change.text("repository") != null) {
            properties.add(new RepositoryProperty(new RepositoryProperty.Repository(change.text("repository"))));
        }
        List<BibliographyProperty.Work> works = works(change.list("bibliography"));
        if (!works.isEmpty()) {
            BibliographyProperty bibliography = new BibliographyProperty();
            works.forEach(bibliography::add);
            properties.add(bibliography);
        }
        if (change.text("text") != null) {
            properties.add(new TextProperty(TEXT, change.text("text")));
        }
        return properties;
    }
}

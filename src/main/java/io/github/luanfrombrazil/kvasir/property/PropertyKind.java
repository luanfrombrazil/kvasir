package io.github.luanfrombrazil.kvasir.property;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * One kind of property, described in one place (A4): its name in the card file, how it is read
 * back, how an empty one is made, how many items it holds and what comes and goes with it. The
 * card editor, the level editor, the list and the filter ask here instead of knowing each kind.
 *
 * @param <P> the property
 */
public final class PropertyKind<P extends Property> {

    public static final PropertyKind<StateProperty> STATE =
            new PropertyKind<>(StateProperty.KIND, StateProperty.class, StateProperty::fromData, null, null, List.of());
    public static final PropertyKind<ProgressProperty> PROGRESS = new PropertyKind<>(ProgressProperty.KIND,
            ProgressProperty.class, data -> new ProgressProperty(), ProgressProperty::new, null, List.of());
    /** The checklist; the progress bar comes with it and goes with it. */
    public static final PropertyKind<TasksProperty> TASKS = new PropertyKind<>(TasksProperty.KIND, TasksProperty.class,
            TasksProperty::fromData, TasksProperty::new, tasks -> tasks.tasks().size(), List.of(PROGRESS));
    public static final PropertyKind<TextProperty> TEXT =
            new PropertyKind<>(TextProperty.KIND, TextProperty.class, TextProperty::fromData, null, null, List.of());
    public static final PropertyKind<SelectionProperty> SELECTION = new PropertyKind<>(SelectionProperty.KIND,
            SelectionProperty.class, SelectionProperty::fromData, null, null, List.of());
    public static final PropertyKind<DateProperty> DATE =
            new PropertyKind<>(DateProperty.KIND, DateProperty.class, DateProperty::fromData, null, null, List.of());
    public static final PropertyKind<VideosProperty> VIDEOS = new PropertyKind<>(VideosProperty.KIND,
            VideosProperty.class, VideosProperty::fromData, VideosProperty::new, videos -> videos.videos().size(),
            List.of());
    public static final PropertyKind<RepositoryProperty> REPOSITORY = new PropertyKind<>(RepositoryProperty.KIND,
            RepositoryProperty.class, RepositoryProperty::fromData, null, null, List.of());
    public static final PropertyKind<BibliographyProperty> BIBLIOGRAPHY = new PropertyKind<>(BibliographyProperty.KIND,
            BibliographyProperty.class, BibliographyProperty::fromData, BibliographyProperty::new,
            bibliography -> bibliography.works().size(), List.of());

    private static final List<PropertyKind<?>> ALL =
            List.of(STATE, TASKS, PROGRESS, TEXT, SELECTION, DATE, VIDEOS, REPOSITORY, BIBLIOGRAPHY);

    private final String key;
    private final Class<P> type;
    private final Function<Map<String, Object>, P> read;
    private final Supplier<P> create;
    private final ToIntFunction<P> count;
    private final List<PropertyKind<?>> companions;

    private PropertyKind(String key, Class<P> type, Function<Map<String, Object>, P> read, Supplier<P> create,
                         ToIntFunction<P> count, List<PropertyKind<?>> companions) {
        this.key = key;
        this.type = type;
        this.read = read;
        this.create = create;
        this.count = count;
        this.companions = companions;
    }

    /** The kind with that name in the card file, when this version knows it. */
    public static Optional<PropertyKind<?>> named(String key) {
        return ALL.stream().filter(kind -> kind.key.equals(key)).findFirst();
    }

    /** The name of the kind in the card file. */
    public String key() {
        return key;
    }

    public Class<P> type() {
        return type;
    }

    public P read(Map<String, Object> data) {
        return read.apply(data);
    }

    /** A new, empty one, for a card that gains it; only for the kinds that start empty. */
    public P create() {
        if (create == null) {
            throw new UnsupportedOperationException(key + " has no empty form");
        }
        return create.get();
    }

    /** How many items it holds: tasks, videos, works; 1 for a kind that is a single value. */
    public int count(P property) {
        return count == null ? 1 : count.applyAsInt(property);
    }

    /** With no item left, the property is no more: an empty field is no property. */
    public boolean isEmpty(P property) {
        return count != null && count.applyAsInt(property) == 0;
    }

    /** The kinds that a card gains and loses together with this one, as the bar with the tasks. */
    public List<PropertyKind<?>> companions() {
        return companions;
    }

    @Override
    public String toString() {
        return key;
    }
}

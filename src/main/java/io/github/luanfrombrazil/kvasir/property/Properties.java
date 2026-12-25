package io.github.luanfrombrazil.kvasir.property;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** Knows every kind of property, to rebuild them from the card files. */
public final class Properties {

    private static final Map<String, Function<Map<String, Object>, Property>> READERS = Map.of(
            StateProperty.KIND, StateProperty::fromData,
            TasksProperty.KIND, TasksProperty::fromData,
            ProgressProperty.KIND, data -> new ProgressProperty(),
            TextProperty.KIND, TextProperty::fromData,
            SelectionProperty.KIND, SelectionProperty::fromData,
            DateProperty.KIND, DateProperty::fromData,
            VideosProperty.KIND, VideosProperty::fromData,
            RepositoryProperty.KIND, RepositoryProperty::fromData,
            BibliographyProperty.KIND, BibliographyProperty::fromData);

    /** Kinds that were taken out of the app on purpose: they are dropped on reading, as before. */
    private static final Set<String> RETIRED = Set.of("flashcard");

    private Properties() {
    }

    /**
     * The property of that kind; one this version does not know comes back as an
     * {@link UnknownProperty}, so it is written again as it was. Empty when there is no kind or the
     * kind was retired (the old flashcard of D-115).
     */
    public static Optional<Property> fromData(String kind, Map<String, Object> data) {
        if (kind == null || RETIRED.contains(kind)) {
            return Optional.empty();
        }
        Function<Map<String, Object>, Property> reader = READERS.get(kind);
        return Optional.of(reader != null ? reader.apply(data) : new UnknownProperty(kind, data));
    }
}

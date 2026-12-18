package io.github.luanfrombrazil.kvasir.filter;

import java.util.List;

/**
 * A property a rule can look at, as the asker offers it: the state, the type, a selection, a date,
 * the progress... A field of kind SELECTION lists its options; the others have none.
 *
 * @param key  how the rules name it, such as "state" or "selection:semestre"
 * @param name what the screen shows, such as "Estado"
 */
public record Field(String key, String name, Filter.Kind kind, List<Option> options) {

    /** An option of a selection field; the color is a web color, or null. */
    public record Option(String id, String name, String color) {
    }

    public Field {
        options = List.copyOf(options);
    }

    public Field(String key, String name, Filter.Kind kind) {
        this(key, name, kind, List.of());
    }

    public String optionName(String id) {
        return options.stream().filter(o -> o.id().equals(id)).map(Option::name).findFirst().orElse(id);
    }
}

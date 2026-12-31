package io.github.luanfrombrazil.kvasir.property;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A property of a kind this version does not know, from a newer version or another person's
 * track. Nothing shows it, but it is written back as it was read, so saving the card keeps it.
 */
public record UnknownProperty(String kind, Map<String, Object> data) implements Property {

    public UnknownProperty {
        Map<String, Object> copy = new LinkedHashMap<>(data);
        copy.remove("kind");
        data = java.util.Collections.unmodifiableMap(copy);
    }

    @Override
    public Map<String, Object> toData() {
        return data;
    }
}

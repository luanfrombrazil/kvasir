package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.filter.Filter;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The saved views of one module of a track (2.3): each with its name, its filter and the module's
 * own choices, such as the columns of the list. One of them is the one shown. Kept in the track's
 * file under views.&lt;module&gt;.
 */
final class SavedViews {

    /** @param options the module's own choices, as plain data */
    record View(String id, String name, Filter.Group filter, Map<String, Object> options) {

        View {
            options = Map.copyOf(options);
        }

        View withFilter(Filter.Group filter) {
            return new View(id, name, filter, options);
        }

        View withName(String name) {
            return new View(id, name, filter, options);
        }

        View withOption(String key, Object value) {
            Map<String, Object> changed = new LinkedHashMap<>(options);
            if (value == null) {
                changed.remove(key);
            } else {
                changed.put(key, value);
            }
            return new View(id, name, filter, changed);
        }

        Map<String, Object> toData() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", id);
            data.put("name", name);
            if (!Filter.isEmpty(filter)) {
                data.put("filter", filter.toData());
            }
            data.putAll(options);
            return data;
        }
    }

    private static final java.util.Set<String> OWN_KEYS = java.util.Set.of("id", "name", "filter");

    private final Track track;
    private final String module;
    private final List<View> views = new ArrayList<>();
    private String current;

    private SavedViews(Track track, String module) {
        this.track = track;
        this.module = module;
    }

    /** The views of the module in the track; a module that has none has its first one, unfiltered. */
    static SavedViews of(Track track, String module, String firstName) {
        SavedViews saved = new SavedViews(track, module);
        if (track.views().get(module) instanceof Map<?, ?> data) {
            if (data.get("saved") instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> view && view.get("id") instanceof String id) {
                        Map<String, Object> options = new LinkedHashMap<>();
                        view.forEach((key, value) -> {
                            if (!OWN_KEYS.contains(String.valueOf(key))) {
                                options.put(String.valueOf(key), value);
                            }
                        });
                        saved.views.add(new View(id, view.get("name") instanceof String name ? name : firstName,
                                Filter.rootFromData(view.get("filter")), options));
                    }
                }
            }
            saved.current = data.get("current") instanceof String id ? id : null;
        }
        if (saved.views.isEmpty()) {
            saved.views.add(new View("main", firstName, Filter.Group.EMPTY, Map.of()));
        }
        if (saved.current == null || saved.views.stream().noneMatch(v -> v.id().equals(saved.current))) {
            saved.current = saved.views.getFirst().id();
        }
        return saved;
    }

    List<View> all() {
        return List.copyOf(views);
    }

    View current() {
        return views.stream().filter(v -> v.id().equals(current)).findFirst().orElse(views.getFirst());
    }

    void select(String id) {
        if (views.stream().anyMatch(v -> v.id().equals(id))) {
            current = id;
            store();
        }
    }

    /** The view shown, changed: its filter or one of its choices. */
    void update(View changed) {
        for (int i = 0; i < views.size(); i++) {
            if (views.get(i).id().equals(changed.id())) {
                views.set(i, changed);
            }
        }
        store();
    }

    /** Salvar como visualização: a copy of the one shown, with its rules, that from then on changes apart. */
    View saveAs(String name) {
        View copy = new View(UUID.randomUUID().toString().substring(0, 8), name, current().filter(), current().options());
        views.add(copy);
        current = copy.id();
        store();
        return copy;
    }

    void rename(String id, String name) {
        views.replaceAll(v -> v.id().equals(id) ? v.withName(name) : v);
        store();
    }

    /** The last one stays: a module always has a view. */
    boolean delete(String id) {
        if (views.size() <= 1) {
            return false;
        }
        views.removeIf(v -> v.id().equals(id));
        if (id.equals(current)) {
            current = views.getFirst().id();
        }
        store();
        return true;
    }

    private void store() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("current", current);
        data.put("saved", views.stream().map(View::toData).toList());
        track.views().put(module, data);
    }
}

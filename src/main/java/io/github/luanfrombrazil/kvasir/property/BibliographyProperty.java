package io.github.luanfrombrazil.kvasir.property;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The bibliography of a card: works of the Biblioteca, by the key the Estante gives them (the path
 * inside the Biblioteca). The title and author are kept too, so a work whose file went away still
 * shows as a ghost (D-85).
 */
public final class BibliographyProperty implements Property {

    public static final String KIND = "bibliography";

    /**
     * @param key    the path of the file inside the Biblioteca, with /
     * @param title  the title when it was added
     * @param author null when unknown
     * @param main   a main work of the card, or a complementary one
     */
    public record Work(String key, String title, String author, boolean main) {

        public Work withMain(boolean main) {
            return new Work(key, title, author, main);
        }
    }

    private final List<Work> works = new ArrayList<>();

    @SuppressWarnings("unchecked")
    static BibliographyProperty fromData(Map<String, Object> data) {
        BibliographyProperty property = new BibliographyProperty();
        for (Map<String, Object> item : (List<Map<String, Object>>) data.getOrDefault("items", List.of())) {
            Object key = item.get("key");
            if (key == null) {
                continue;
            }
            Object title = item.get("title");
            Object author = item.get("author");
            property.works.add(new Work(key.toString(), title == null ? key.toString() : title.toString(),
                    author == null ? null : author.toString(), Boolean.TRUE.equals(item.get("main"))));
        }
        return property;
    }

    public List<Work> works() {
        return works;
    }

    /** The work joins the bibliography, once. */
    public void add(Work work) {
        if (!has(work.key())) {
            works.add(work);
        }
    }

    public boolean has(String key) {
        return works.stream().anyMatch(work -> work.key().equals(key));
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Map<String, Object> toData() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Work work : works) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", work.key());
            item.put("title", work.title());
            if (work.author() != null) {
                item.put("author", work.author());
            }
            if (work.main()) {
                item.put("main", true);
            }
            items.add(item);
        }
        return Map.of("items", items);
    }
}

package io.github.luanfrombrazil.kvasir.property;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The repository of a Projeto (D-109): its link on GitHub, and what was found about it on the
 * public API, kept in the card so the card shows it offline. A link whose data was not fetched
 * yet keeps only the link.
 */
public final class RepositoryProperty implements Property {

    public static final String KIND = "repository";

    /**
     * What is known about a repository.
     *
     * @param languages  the bytes of each language, the largest first
     * @param commitDate when the last commit was made, as an ISO instant, or null
     * @param readme     the start of the README, in Markdown, or null
     * @param fetched    the day the data was fetched, as yyyy-MM-dd, or null when never
     */
    public record Repository(String url, String owner, String name, String description, List<String> topics,
                             int stars, int issues, int pulls, Map<String, Long> languages, String commitSha,
                             String commitMessage, String branch, String commitDate, String readme, String fetched) {

        public Repository {
            topics = topics == null ? List.of() : List.copyOf(topics);
            languages = languages == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(languages));
        }

        /** Only the link, before its data is fetched. */
        public Repository(String url) {
            this(url, null, null, null, List.of(), 0, 0, 0, Map.of(), null, null, null, null, null, null);
        }

        /** Whether its data was already fetched. */
        public boolean known() {
            return fetched != null;
        }
    }

    private Repository repository;

    public RepositoryProperty(Repository repository) {
        this.repository = repository;
    }

    public Repository repository() {
        return repository;
    }

    public void setRepository(Repository repository) {
        this.repository = repository;
    }

    @SuppressWarnings("unchecked")
    static RepositoryProperty fromData(Map<String, Object> data) {
        Object url = data.get("url");
        Map<String, Long> languages = new LinkedHashMap<>();
        if (data.get("languages") instanceof Map<?, ?> found) {
            found.forEach((language, bytes) -> {
                if (language != null && bytes instanceof Number number) {
                    languages.put(language.toString(), number.longValue());
                }
            });
        }
        List<String> topics = new ArrayList<>();
        if (data.get("topics") instanceof List<?> list) {
            list.forEach(topic -> topics.add(String.valueOf(topic)));
        }
        return new RepositoryProperty(new Repository(url == null ? "" : url.toString(), text(data, "owner"),
                text(data, "name"), text(data, "description"), topics, number(data, "stars"), number(data, "issues"),
                number(data, "pulls"), languages, text(data, "commit"), text(data, "message"), text(data, "branch"),
                text(data, "committed"), text(data, "readme"), text(data, "fetched")));
    }

    private static String text(Map<String, Object> data, String key) {
        Object value = data.get(key);
        return value == null ? null : value.toString();
    }

    private static int number(Map<String, Object> data, String key) {
        return data.get(key) instanceof Number number ? number.intValue() : 0;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Map<String, Object> toData() {
        Repository r = repository;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("url", r.url());
        put(data, "owner", r.owner());
        put(data, "name", r.name());
        put(data, "description", r.description());
        if (!r.topics().isEmpty()) {
            data.put("topics", new ArrayList<>(r.topics()));
        }
        if (r.known()) {
            data.put("stars", r.stars());
            data.put("issues", r.issues());
            data.put("pulls", r.pulls());
        }
        if (!r.languages().isEmpty()) {
            data.put("languages", new LinkedHashMap<>(r.languages()));
        }
        put(data, "commit", r.commitSha());
        put(data, "message", r.commitMessage());
        put(data, "branch", r.branch());
        put(data, "committed", r.commitDate());
        put(data, "readme", r.readme());
        put(data, "fetched", r.fetched());
        return data;
    }

    private static void put(Map<String, Object> data, String key, String value) {
        if (value != null) {
            data.put(key, value);
        }
    }
}

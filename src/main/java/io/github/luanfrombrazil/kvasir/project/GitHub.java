package io.github.luanfrombrazil.kvasir.project;

import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The links and the answers of GitHub, apart from the network so the tests can read them. */
public final class GitHub {

    private static final Pattern REPOSITORY = Pattern.compile(
            "^(?:https?://)?(?:www\\.)?github\\.com/([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))/([A-Za-z0-9._-]+?)(?:\\.git)?/?(?:[?#/].*)?$");
    /** How much of the README is kept in the card: its start is all the card shows. */
    static final int README_KEPT = 4000;

    /** The grey of a language GitHub gives no color, and of the rest of a project's languages. */
    public static final String OTHER = "#8b8f98";
    /** The colors GitHub gives the common languages; any other is grey. */
    private static final Map<String, String> COLORS = Map.ofEntries(
            Map.entry("java", "#b07219"), Map.entry("css", "#663399"), Map.entry("shell", "#89e051"),
            Map.entry("javascript", "#f1e05a"), Map.entry("typescript", "#3178c6"), Map.entry("python", "#3572a5"),
            Map.entry("html", "#e34c26"), Map.entry("kotlin", "#a97bff"), Map.entry("c", "#555555"),
            Map.entry("c++", "#f34b7d"), Map.entry("c#", "#178600"), Map.entry("go", "#00add8"),
            Map.entry("rust", "#dea584"), Map.entry("tex", "#3d6117"), Map.entry("ruby", "#701516"),
            Map.entry("php", "#4f5d95"), Map.entry("swift", "#f05138"), Map.entry("dart", "#00b4ab"),
            Map.entry("vue", "#41b883"), Map.entry("jupyter notebook", "#da5b0b"), Map.entry("lua", "#000080"),
            Map.entry("makefile", "#427819"), Map.entry("dockerfile", "#384d54"), Map.entry("batchfile", "#c1f12e"),
            Map.entry("powershell", "#012456"), Map.entry("scss", "#c6538c"), Map.entry("r", "#198ce7"),
            Map.entry("scala", "#c22d40"), Map.entry("haskell", "#5e5086"), Map.entry("elixir", "#6e4a7e"));

    private GitHub() {
    }

    /** The color of a language on GitHub, as #rrggbb. */
    public static String colorOf(String language) {
        return COLORS.getOrDefault(language == null ? "" : language.toLowerCase(java.util.Locale.ROOT), OTHER);
    }

    /** Whether the link is of a repository on GitHub. */
    public static boolean isRepository(String url) {
        return repository(url).isPresent();
    }

    /** The owner and the name of the repository of the link, or empty. */
    public static Optional<String[]> repository(String url) {
        if (url == null) {
            return Optional.empty();
        }
        Matcher matcher = REPOSITORY.matcher(url.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(new String[]{matcher.group(1), matcher.group(2)});
    }

    /** The plain link, https://github.com/owner/name. */
    public static String canonical(String url) {
        return repository(url).map(r -> "https://github.com/" + r[0] + "/" + r[1]).orElse(url);
    }

    static Object json(String text) {
        return new Load(LoadSettings.builder().setCodePointLimit(20_000_000).build()).loadFromString(text);
    }

    /**
     * The repository from the answers of the API.
     *
     * @param repo      /repos/owner/name
     * @param languages /repos/owner/name/languages
     * @param commits   /repos/owner/name/commits?per_page=1, or null
     * @param pulls     how many pull requests are open
     * @param readme    the README as it is written, or null
     */
    static RepositoryProperty.Repository fromApi(String url, String repo, String languages, String commits, int pulls,
                                                 String readme, LocalDate today) {
        if (!(json(repo) instanceof Map<?, ?> data) || data.get("name") == null) {
            throw new IllegalArgumentException("Not a repository");
        }
        String owner = data.get("owner") instanceof Map<?, ?> o && o.get("login") != null ? o.get("login").toString()
                : repository(url).map(r -> r[0]).orElse(null);
        List<String> topics = new ArrayList<>();
        if (data.get("topics") instanceof List<?> list) {
            list.forEach(t -> topics.add(String.valueOf(t)));
        }
        Map<String, Long> bytes = new LinkedHashMap<>();
        if (languages != null && json(languages) instanceof Map<?, ?> found) {
            found.entrySet().stream()
                    .filter(e -> e.getValue() instanceof Number)
                    .sorted((a, b) -> Long.compare(((Number) b.getValue()).longValue(), ((Number) a.getValue()).longValue()))
                    .forEach(e -> bytes.put(e.getKey().toString(), ((Number) e.getValue()).longValue()));
        }
        String sha = null;
        String message = null;
        String date = null;
        if (commits != null && json(commits) instanceof List<?> list && !list.isEmpty()
                && list.getFirst() instanceof Map<?, ?> first) {
            sha = text(first.get("sha"));
            if (sha != null && sha.length() > 7) {
                sha = sha.substring(0, 7);
            }
            if (first.get("commit") instanceof Map<?, ?> commit) {
                message = text(commit.get("message"));
                if (message != null) {
                    message = message.lines().findFirst().orElse("").strip();
                }
                if (commit.get("committer") instanceof Map<?, ?> committer) {
                    date = text(committer.get("date"));
                }
            }
        }
        int openIssues = data.get("open_issues_count") instanceof Number n ? n.intValue() : 0;
        String kept = readme == null ? null : readme.length() > README_KEPT ? readme.substring(0, README_KEPT) : readme;
        return new RepositoryProperty.Repository(canonical(url), owner, data.get("name").toString(),
                text(data.get("description")), topics,
                data.get("stargazers_count") instanceof Number n ? n.intValue() : 0,
                Math.max(0, openIssues - pulls), pulls, bytes, sha, message, text(data.get("default_branch")), date,
                kept, today.toString());
    }

    /** How many items a search found: total_count of /search/issues. */
    static int totalCount(String search) {
        return json(search) instanceof Map<?, ?> data && data.get("total_count") instanceof Number n ? n.intValue() : 0;
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }
}

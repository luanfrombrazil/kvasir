package io.github.luanfrombrazil.kvasir.project;

import io.github.luanfrombrazil.kvasir.github.GitHubApi;
import io.github.luanfrombrazil.kvasir.json.Json;
import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * A repository from the public API of GitHub. Without a token only public repositories are seen;
 * with one, the private ones its owner can read too.
 */
public final class GitHubSource implements RepositorySource {

    private static final String API = GitHubApi.API;

    private final GitHubApi api;

    /** @param token the personal token, or a supplier that gives null when there is none */
    public GitHubSource(Supplier<String> token) {
        this.api = new GitHubApi(token);
    }

    /** The token of the user's configuration, or else GITHUB_TOKEN or GH_TOKEN, when one is set. */
    public GitHubSource() {
        this(io.github.luanfrombrazil.kvasir.config.UserConfig::githubTokenOrEnvironment);
    }

    /**
     * Whether GitHub takes the token, and whose it is.
     *
     * @return the login of its owner
     * @throws IOException when offline or when the token is refused
     */
    public String check(String candidate) throws IOException {
        String answer = new GitHubApi(() -> candidate).get("/user", GitHubApi.JSON);
        if (Json.parse(answer) instanceof java.util.Map<?, ?> user && user.get("login") != null) {
            return user.get("login").toString();
        }
        throw new IOException("Unexpected answer");
    }

    @Override
    public RepositoryProperty.Repository fetch(String url, LocalDate day) throws IOException {
        String[] repository = GitHub.repository(url).orElseThrow(() -> new IOException("Not a GitHub repository: " + url));
        String path = API + "/repos/" + repository[0] + "/" + repository[1];
        String repo = get(path, GitHubApi.JSON);
        String languages = optional(path + "/languages", GitHubApi.JSON);
        String commits = optional(path + "/commits?per_page=1", GitHubApi.JSON);
        String readme = optional(path + "/readme", "application/vnd.github.raw");
        int pulls = 0;
        String search = optional(API + "/search/issues?per_page=1&q="
                + URLEncoder.encode("repo:" + repository[0] + "/" + repository[1] + " is:pr is:open", StandardCharsets.UTF_8),
                GitHubApi.JSON);
        if (search != null) {
            pulls = GitHub.totalCount(search);
        }
        try {
            return GitHub.fromApi(url, repo, languages, commits, pulls, readme, day);
        } catch (RuntimeException e) {
            throw new IOException("Unexpected answer for " + url, e);
        }
    }

    /** What only completes the card: without it the repository still has its name and counts. */
    private String optional(String url, String accept) {
        try {
            return get(url, accept);
        } catch (IOException e) {
            return null;
        }
    }

    private String get(String url, String accept) throws IOException {
        return api.get(url, accept);
    }
}

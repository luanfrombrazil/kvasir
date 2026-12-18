package io.github.luanfrombrazil.kvasir.project;

import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * A repository from the public API of GitHub. Without a token only public repositories are seen;
 * with one, the private ones its owner can read too.
 */
public final class GitHubSource implements RepositorySource {

    private static final String API = "https://api.github.com";

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final Supplier<String> token;

    /** @param token the personal token, or a supplier that gives null when there is none */
    public GitHubSource(Supplier<String> token) {
        this.token = token;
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
        String answer = new GitHubSource(() -> candidate).get(API + "/user", "application/vnd.github+json");
        if (GitHub.json(answer) instanceof java.util.Map<?, ?> user && user.get("login") != null) {
            return user.get("login").toString();
        }
        throw new IOException("Unexpected answer");
    }

    @Override
    public RepositoryProperty.Repository fetch(String url) throws IOException {
        String[] repository = GitHub.repository(url).orElseThrow(() -> new IOException("Not a GitHub repository: " + url));
        String path = API + "/repos/" + repository[0] + "/" + repository[1];
        String repo = get(path, "application/vnd.github+json");
        String languages = optional(path + "/languages", "application/vnd.github+json");
        String commits = optional(path + "/commits?per_page=1", "application/vnd.github+json");
        String readme = optional(path + "/readme", "application/vnd.github.raw");
        int pulls = 0;
        String search = optional(API + "/search/issues?per_page=1&q="
                + URLEncoder.encode("repo:" + repository[0] + "/" + repository[1] + " is:pr is:open", StandardCharsets.UTF_8),
                "application/vnd.github+json");
        if (search != null) {
            pulls = GitHub.totalCount(search);
        }
        try {
            return GitHub.fromApi(url, repo, languages, commits, pulls, readme, LocalDate.now());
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
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", accept)
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "Kvasir");
        String secret = token.get();
        if (secret != null && !secret.isBlank()) {
            request.header("Authorization", "Bearer " + secret.strip());
        }
        try {
            HttpResponse<String> response = client.send(request.GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                throw new IOException("HTTP " + response.statusCode() + " for " + url);
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }
}

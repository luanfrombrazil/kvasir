package io.github.luanfrombrazil.kvasir.github;

import io.github.luanfrombrazil.kvasir.net.Http;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * The REST API of GitHub, for the Projetos card and for Versões: the same headers, the same
 * token, the same client. Without a token only public data is seen.
 */
public final class GitHubApi {

    public static final String API = "https://api.github.com";
    public static final String JSON = "application/vnd.github+json";

    private final Supplier<String> token;

    /** @param token the personal token, or a supplier that gives null when there is none */
    public GitHubApi(Supplier<String> token) {
        this.token = token;
    }

    /** The body of a 2xx answer to GET on this path of the API, in the format "accept" asks. */
    public String get(String path, String accept) throws IOException {
        return Http.ok(request(path, accept).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /** The answer to POST of this JSON on this path, whatever its status, waiting up to "wait". */
    public HttpResponse<String> post(String path, String json, Duration wait) throws IOException {
        return Http.send(request(path, JSON).timeout(wait).POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path, String accept) {
        HttpRequest.Builder request = Http.request(path.startsWith("https://") ? path : API + path)
                .header("Accept", accept)
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "Kvasir");
        String secret = token.get();
        if (secret != null && !secret.isBlank()) {
            request.header("Authorization", "Bearer " + secret.strip());
        }
        return request;
    }
}

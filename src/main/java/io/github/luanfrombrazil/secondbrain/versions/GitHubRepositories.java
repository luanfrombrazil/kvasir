package io.github.luanfrombrazil.secondbrain.versions;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Makes the empty repository a track or the vault is published to, on the GitHub account of the
 * token of Configurações. Private, since notes are personal until the user says otherwise.
 */
public final class GitHubRepositories {

    private static final Pattern CLONE_URL = Pattern.compile("\"clone_url\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern MESSAGE = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpClient client;
    private final String api;

    public GitHubRepositories() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build(), "https://api.github.com");
    }

    GitHubRepositories(HttpClient client, String api) {
        this.client = client;
        this.api = api;
    }

    /** A name GitHub accepts, from a track's: letters, digits, ., - and _. */
    public static String repositoryName(String name) {
        String plain = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String cleaned = plain.strip().replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("-{2,}", "-")
                .replaceAll("^[-.]+|[-.]+$", "");
        return cleaned.isEmpty() ? "trilha" : cleaned;
    }

    /** Creates the repository and gives its https link, to publish to. */
    public String create(String token, String name, boolean privateRepository) throws IOException {
        if (token == null || token.isBlank()) {
            throw new IOException("Sem token do GitHub em Configurações");
        }
        String body = "{\"name\":\"" + repositoryName(name) + "\",\"private\":" + privateRepository
                + ",\"auto_init\":false,\"description\":\"SecondBrain\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(api + "/user/repos"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + token.strip())
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "SecondBrain")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido");
        }
        Matcher url = CLONE_URL.matcher(response.body());
        if (response.statusCode() / 100 == 2 && url.find()) {
            return url.group(1);
        }
        Matcher message = MESSAGE.matcher(response.body());
        String reason = response.statusCode() == 422 ? "Já existe um repositório com esse nome no GitHub"
                : message.find() ? message.group(1) : "HTTP " + response.statusCode();
        throw new IOException("O GitHub não criou o repositório: " + reason);
    }
}

package io.github.luanfrombrazil.kvasir.versions;

import io.github.luanfrombrazil.kvasir.github.GitHubApi;
import io.github.luanfrombrazil.kvasir.json.Json;
import io.github.luanfrombrazil.kvasir.text.Fold;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * Makes the empty repository a track or the vault is published to, on the GitHub account of the
 * token of Configurações. Private, since notes are personal until the user says otherwise.
 */
public final class GitHubRepositories {

    /** A name GitHub accepts, from a track's: letters, digits, ., - and _. */
    public static String repositoryName(String name) {
        String plain = Fold.accents(name);
        String cleaned = plain.strip().replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("-{2,}", "-")
                .replaceAll("^[-.]+|[-.]+$", "");
        return cleaned.isEmpty() ? "trilha" : cleaned;
    }

    /** Creates the repository and gives its https link, to publish to. */
    public String create(String token, String name, boolean privateRepository) throws IOException {
        if (!GitSettings.current().github()) {
            throw new IOException("O app só cria o repositório no GitHub; crie no servidor e cole o link");
        }
        if (token == null || token.isBlank()) {
            throw new IOException("Sem token do GitHub em Configurações");
        }
        String body = "{\"name\":\"" + repositoryName(name) + "\",\"private\":" + privateRepository
                + ",\"auto_init\":false,\"description\":\"Kvasir\"}";
        HttpResponse<String> response = new GitHubApi(() -> token).post("/user/repos", body, Duration.ofSeconds(30));
        Map<?, ?> answer = object(response.body());
        if (response.statusCode() / 100 == 2 && answer.get("clone_url") instanceof String url) {
            return url;
        }
        String reason = response.statusCode() == 422 ? "Já existe um repositório com esse nome no GitHub"
                : answer.get("message") instanceof String message ? message : "HTTP " + response.statusCode();
        throw new IOException("O GitHub não criou o repositório: " + reason);
    }

    /** The JSON object of the answer, or empty when it is not one. */
    private static Map<?, ?> object(String body) {
        try {
            return Json.parse(body) instanceof Map<?, ?> map ? map : Map.of();
        } catch (IllegalArgumentException notJson) {
            return Map.of();
        }
    }
}

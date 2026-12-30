package io.github.luanfrombrazil.kvasir.versions;

import io.github.luanfrombrazil.kvasir.json.Json;
import io.github.luanfrombrazil.kvasir.net.Http;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Testar conexão with a GitLab or a Gitea: whose the token is, from the server's own API. */
public final class GitServers {

    private GitServers() {
    }

    /** The login of the token's owner on that server; fails when the server says no or cannot be reached. */
    public static String check(String server, String token) throws IOException {
        IOException last = null;
        // GitLab, then Gitea and Forgejo.
        for (String[] api : new String[][]{{"/api/v4/user", "PRIVATE-TOKEN", token, "username"},
                {"/api/v1/user", "Authorization", "token " + token, "login"}}) {
            try {
                String body = Http.ok(Http.request(server + api[0]).header(api[1], api[2]).GET().build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (Json.parse(body) instanceof Map<?, ?> user && user.get(api[3]) instanceof String login) {
                    return login;
                }
            } catch (IOException | IllegalArgumentException e) {
                last = e instanceof IOException io ? io : new IOException(e.getMessage());
            }
        }
        throw last == null ? new IOException("HTTP 401") : last;
    }
}

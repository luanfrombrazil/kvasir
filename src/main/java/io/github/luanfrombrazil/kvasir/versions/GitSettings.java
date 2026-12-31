package io.github.luanfrombrazil.kvasir.versions;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configurações › Git: who signs the versions, the server of the account, whether the news of the
 * authors are looked for when the app opens, the message of a version, and where git is. One for
 * the whole app; the token itself stays in the user's configuration, outside the vault.
 *
 * @param name         the name of the versions; empty uses git's, or the notes' author
 * @param email        the e-mail of the versions; empty uses git's
 * @param server       empty: GitHub, the only server for now (a GitLab or Gitea address, read from before, is dropped)
 * @param checkOnOpen  whether the tracks of other people are looked at for news when the app opens, without downloading
 * @param message      the message of Salvar versão, with {data}, {trilha} and {mudanças}
 * @param executable   the path of git; empty finds it
 */
public record GitSettings(String name, String email, String server, boolean checkOnOpen, String message,
                          String executable) {

    public static final String DEFAULT_MESSAGE = "Versão de {data}";
    public static final GitSettings DEFAULT = new GitSettings("", "", "", true, DEFAULT_MESSAGE, "");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static volatile GitSettings current = DEFAULT;

    public GitSettings {
        name = clean(name);
        email = clean(email);
        server = clean(server).replaceAll("/+$", "");
        if (!server.isEmpty() && !server.startsWith("http")) {
            server = "https://" + server;
        }
        if (server.equals("https://github.com")) {
            server = "";
        }
        message = clean(message).isEmpty() ? DEFAULT_MESSAGE : clean(message);
        executable = clean(executable);
    }

    private static String clean(String text) {
        return text == null ? "" : text.strip();
    }

    public static GitSettings current() {
        return current;
    }

    public static void set(GitSettings settings) {
        current = settings == null ? DEFAULT : settings;
    }

    /** The address the token goes to: GitHub's, or the server's. */
    public String host() {
        return server.isEmpty() ? "https://github.com" : server;
    }

    public boolean github() {
        return server.isEmpty();
    }

    /** The git to run: the one chosen, or the system's. */
    public String executable(String fallback) {
        return executable.isEmpty() ? fallback : executable;
    }

    /**
     * The message of a version: {data} is when, {trilha} the track or Acervo geral, {mudanças} what
     * changed; without {mudanças} what changed comes after a colon, as before.
     */
    public String message(String track, String changes, LocalDateTime when) {
        String text = message.replace("{data}", when.format(WHEN)).replace("{trilha}", track == null ? "" : track);
        if (message.contains("{mudanças}")) {
            return text.replace("{mudanças}", changes == null ? "" : changes).strip();
        }
        return changes == null || changes.isEmpty() ? text : text + ": " + changes;
    }

    public GitSettings withIdentity(String newName, String newEmail) {
        return new GitSettings(newName, newEmail, server, checkOnOpen, message, executable);
    }

    public GitSettings withServer(String value) {
        return new GitSettings(name, email, value, checkOnOpen, message, executable);
    }

    public GitSettings withCheckOnOpen(boolean value) {
        return new GitSettings(name, email, server, value, message, executable);
    }

    public GitSettings withMessage(String value) {
        return new GitSettings(name, email, server, checkOnOpen, value, executable);
    }

    public GitSettings withExecutable(String value) {
        return new GitSettings(name, email, server, checkOnOpen, message, value);
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        data.put("email", email);
        data.put("server", server);
        data.put("checkOnOpen", checkOnOpen);
        data.put("message", message);
        data.put("executable", executable);
        return data;
    }

    public static GitSettings fromData(Object value) {
        if (!(value instanceof Map<?, ?> data)) {
            return DEFAULT;
        }
        // Only GitHub for now: a GitLab or a Gitea kept from before does not stay (Publicar only works on GitHub).
        return new GitSettings(text(data, "name"), text(data, "email"), "",
                !(data.get("checkOnOpen") instanceof Boolean b) || b, text(data, "message"), text(data, "executable"));
    }

    private static String text(Map<?, ?> data, String key) {
        return data.get(key) instanceof String s ? s : "";
    }
}

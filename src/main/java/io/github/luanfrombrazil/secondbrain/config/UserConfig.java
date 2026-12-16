package io.github.luanfrombrazil.secondbrain.config;

import io.github.luanfrombrazil.secondbrain.system.OperatingSystem;
import io.github.luanfrombrazil.secondbrain.vault.YamlFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What belongs to the person on this computer and not to the vault: the secrets, such as the
 * token of GitHub. It lives in the config folder of the system (see OperatingSystem.configFolder),
 * never in the vault, so it never goes into its settings nor into its versioning.
 */
public final class UserConfig {

    /** For tests: the folder of the file, instead of the person's own. */
    public static final String FOLDER_PROPERTY = "secondbrain.userConfig";

    private static final String FILE = "user.yaml";
    private static final String GITHUB_TOKEN = "githubToken";

    private UserConfig() {
    }

    /** The file, which may not exist yet. */
    public static Path file() {
        String forced = System.getProperty(FOLDER_PROPERTY);
        if (forced != null && !forced.isBlank()) {
            return Path.of(forced).resolve(FILE);
        }
        return OperatingSystem.current().configFolder().resolve(FILE);
    }

    private static synchronized Map<String, Object> read() {
        Path file = file();
        if (!Files.exists(file)) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> data = YamlFiles.read(file);
            return data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data);
        } catch (IOException | RuntimeException e) {
            return new LinkedHashMap<>();
        }
    }

    private static synchronized void put(String key, String value) throws IOException {
        Map<String, Object> data = read();
        if (value == null || value.isBlank()) {
            data.remove(key);
        } else {
            data.put(key, value.strip());
        }
        YamlFiles.write(file(), data);
    }

    /** The token kept here, or null. */
    public static String githubToken() {
        Object token = read().get(GITHUB_TOKEN);
        return token == null || token.toString().isBlank() ? null : token.toString();
    }

    /** Keeps the token, or takes it away when null or blank. */
    public static void setGithubToken(String token) throws IOException {
        put(GITHUB_TOKEN, token);
    }

    /** The token in use: the one kept here, or else GITHUB_TOKEN or GH_TOKEN of the environment. */
    public static String githubTokenOrEnvironment() {
        String kept = githubToken();
        if (kept != null) {
            return kept;
        }
        String found = System.getenv("GITHUB_TOKEN");
        return found != null && !found.isBlank() ? found : System.getenv("GH_TOKEN");
    }
}

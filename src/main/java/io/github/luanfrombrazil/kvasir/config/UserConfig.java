package io.github.luanfrombrazil.kvasir.config;

import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.system.OperatingSystem;
import io.github.luanfrombrazil.kvasir.vault.YamlFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What belongs to the person on this computer and not to the vault: the secrets, such as the
 * token of GitHub. It lives in the config folder of the system (see OperatingSystem.configFolder),
 * never in the vault, so it never goes into its settings nor into its versioning.
 */
public final class UserConfig {

    /** For tests: the folder of the file, instead of the person's own. */
    public static final String FOLDER_PROPERTY = "kvasir.userConfig";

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
        } catch (IOException e) {
            Log.error("User config not read: " + file, e);
            keepBroken(file);
            return new LinkedHashMap<>();
        }
    }

    /**
     * A file that cannot be read is kept aside (user.yaml.com-erro, then .com-erro-2...) before the
     * next save writes a new one, so what was in it, the token among it, can still be recovered by
     * hand. The same broken text read again is kept once.
     */
    private static void keepBroken(Path file) {
        try {
            byte[] text = Files.readAllBytes(file);
            for (int n = 1; ; n++) {
                Path aside = file.resolveSibling(file.getFileName() + ".com-erro" + (n == 1 ? "" : "-" + n));
                if (!Files.exists(aside)) {
                    Files.write(aside, text);
                    Log.warn("A configuração com erro foi guardada em " + aside);
                    return;
                }
                if (Arrays.equals(Files.readAllBytes(aside), text)) {
                    return;
                }
            }
        } catch (IOException e) {
            Log.error("User config not kept aside: " + file, e);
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

    private static final String THEME = "theme";
    private static final String HIGH_CONTRAST = "highContrast";

    /** The theme of the app, by its id (dark, light, sepia), or null for the default. */
    public static String theme() {
        return read().get(THEME) instanceof String id ? id : null;
    }

    public static boolean highContrast() {
        return "true".equals(String.valueOf(read().get(HIGH_CONTRAST)));
    }

    public static void setTheme(String id, boolean highContrast) throws IOException {
        put(THEME, id);
        put(HIGH_CONTRAST, highContrast ? "true" : null);
    }

    private static final String NO_SHADOWS = "noShadows";

    /** Whether the menus, panels and boxes of the app have their shadow (Aparência › Sombras). */
    public static boolean shadows() {
        return !"true".equals(String.valueOf(read().get(NO_SHADOWS)));
    }

    public static void setShadows(boolean shown) throws IOException {
        put(NO_SHADOWS, shown ? null : "true");
    }

    private static final String FADE = "readerFade";
    private static final String FADE_SECONDS = "readerFadeSeconds";

    /** Whether the window changes slowly between a book and the app of another brightness. */
    public static boolean readerFade() {
        return !"false".equals(String.valueOf(read().get(FADE)));
    }

    /** How long that change takes, in seconds, or the given default. */
    public static double readerFadeSeconds(double fallback) {
        try {
            double seconds = Double.parseDouble(String.valueOf(read().get(FADE_SECONDS)));
            return Double.isFinite(seconds) ? seconds : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static void setReaderFade(boolean on, double seconds) throws IOException {
        put(FADE, on ? null : "false");
        put(FADE_SECONDS, String.format(java.util.Locale.ROOT, "%.1f", seconds));
    }

    private static final String FLASH_WARNING = "flashbangWarning";

    /** Whether a light book in a dark window asks first, when the transition is off. */
    public static boolean flashWarning() {
        return "true".equals(String.valueOf(read().get(FLASH_WARNING)));
    }

    public static void setFlashWarning(boolean on) throws IOException {
        put(FLASH_WARNING, on ? "true" : null);
    }

    private static final String PAGE_STYLES = "pageStyles";

    /** What the user changed in the page styles of the reader, by style (see reader.PageStyles). */
    public static Map<?, ?> pageStyles() {
        return read().get(PAGE_STYLES) instanceof Map<?, ?> styles ? styles : Map.of();
    }

    public static synchronized void setPageStyles(Map<String, Object> styles) throws IOException {
        Map<String, Object> data = read();
        if (styles == null || styles.isEmpty()) {
            data.remove(PAGE_STYLES);
        } else {
            data.put(PAGE_STYLES, styles);
        }
        YamlFiles.write(file(), data);
    }

    private static final String CUSTOM_CSS = "customCss";

    /** The user's style sheet of the Customizado theme, or null. */
    public static Path customCss() {
        return read().get(CUSTOM_CSS) instanceof String path && !path.isBlank() ? Path.of(path) : null;
    }

    public static void setCustomCss(Path file) throws IOException {
        put(CUSTOM_CSS, file == null ? null : file.toAbsolutePath().toString());
    }

    private static final String MCP_ON = "mcpOn";
    private static final String MCP_PORT = "mcpPort";
    private static final String MCP_TOKEN = "mcpToken";
    /** The port of the MCP server when the user has not chosen one. */
    public static final int DEFAULT_MCP_PORT = 47213;

    /** Whether the MCP server starts with the app (M-12): off until the user turns it on. */
    public static boolean mcpOn() {
        return "true".equals(String.valueOf(read().get(MCP_ON)));
    }

    public static void setMcpOn(boolean on) throws IOException {
        put(MCP_ON, on ? "true" : null);
    }

    public static int mcpPort() {
        try {
            int port = Integer.parseInt(String.valueOf(read().get(MCP_PORT)));
            return port > 1024 && port < 65536 ? port : DEFAULT_MCP_PORT;
        } catch (NumberFormatException e) {
            return DEFAULT_MCP_PORT;
        }
    }

    public static void setMcpPort(int port) throws IOException {
        put(MCP_PORT, port == DEFAULT_MCP_PORT ? null : Integer.toString(port));
    }

    private static final String MCP_TEXTS = "mcpTexts";

    /** The user's own instructions, descriptions of the tools and recipes of the MCP server (M-37). */
    public static Map<String, Object> mcpTexts() {
        Object kept = read().get(MCP_TEXTS);
        Map<String, Object> texts = new LinkedHashMap<>();
        if (kept instanceof Map<?, ?> map) {
            map.forEach((k, v) -> texts.put(String.valueOf(k), v));
        }
        return texts;
    }

    public static synchronized void setMcpTexts(Map<String, Object> texts) throws IOException {
        Map<String, Object> data = read();
        if (texts == null || texts.isEmpty()) {
            data.remove(MCP_TEXTS);
        } else {
            data.put(MCP_TEXTS, texts);
        }
        YamlFiles.write(file(), data);
    }

    /** The password the clients send, made once at random and kept here, out of the vault. */
    public static String mcpToken() throws IOException {
        Object kept = read().get(MCP_TOKEN);
        if (kept != null && !kept.toString().isBlank()) {
            return kept.toString();
        }
        return newMcpToken();
    }

    /** A new token: the clients connected with the old one must be connected again. */
    public static String newMcpToken() throws IOException {
        byte[] random = new byte[24];
        new java.security.SecureRandom().nextBytes(random);
        String token = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        put(MCP_TOKEN, token);
        return token;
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

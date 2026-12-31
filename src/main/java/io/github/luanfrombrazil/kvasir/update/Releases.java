package io.github.luanfrombrazil.kvasir.update;

import io.github.luanfrombrazil.kvasir.github.GitHubApi;
import io.github.luanfrombrazil.kvasir.json.Json;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The Releases of the app on GitHub, published by the workflow of each tag vX.Y. */
public final class Releases {

    static final String LATEST = "/repos/luanfrombrazil/kvasir/releases/latest";

    /** The answer of GitHub about the latest Release. */
    public interface Source {
        String latest() throws IOException;
    }

    private final Source source;

    public Releases(Source source) {
        this.source = source;
    }

    /** The Releases of luanfrombrazil/kvasir, public, so asked without a token. */
    public static Releases ofGitHub() {
        GitHubApi api = new GitHubApi(() -> null);
        return new Releases(() -> api.get(LATEST, GitHubApi.JSON));
    }

    /** The latest Release, when it is newer than the running version and has a file that fits. */
    public Optional<Release> newerThan(Version running, Installation installation) throws IOException {
        return newerThan(source.latest(), running, installation);
    }

    /** The same, from the answer of the API. */
    static Optional<Release> newerThan(String answer, Version running, Installation installation) {
        Object parsed;
        try {
            parsed = Json.parse(answer);
        } catch (IllegalArgumentException notJson) {
            return Optional.empty();
        }
        if (!(parsed instanceof Map<?, ?> release) || !(release.get("tag_name") instanceof String tag)) {
            return Optional.empty();
        }
        Optional<Version> version = Version.of(tag).filter(v -> v.isNewerThan(running));
        if (version.isEmpty() || !(release.get("assets") instanceof List<?> assets)) {
            return Optional.empty();
        }
        for (Object asset : assets) {
            if (asset instanceof Map<?, ?> file && file.get("name") instanceof String name
                    && file.get("browser_download_url") instanceof String url && installation.fits(name)) {
                return Optional.of(new Release(version.get(), name, url));
            }
        }
        return Optional.empty();
    }
}

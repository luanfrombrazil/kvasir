package io.github.luanfrombrazil.kvasir.update;

import io.github.luanfrombrazil.kvasir.github.GitHubApi;
import io.github.luanfrombrazil.kvasir.json.Json;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Releases of the app on GitHub, published by the workflow of each tag vX.Y or vX.Y-label;
 * those with a label are pre-releases, offered only to a pre-release.
 */
public final class Releases {

    static final String LIST = "/repos/luanfrombrazil/kvasir/releases?per_page=30";

    /** The answer of GitHub listing the Releases, newest first. */
    public interface Source {
        String releases() throws IOException;
    }

    private final Source source;

    public Releases(Source source) {
        this.source = source;
    }

    /** The Releases of luanfrombrazil/kvasir, public, so asked without a token. */
    public static Releases ofGitHub() {
        GitHubApi api = new GitHubApi(() -> null);
        return new Releases(() -> api.get(LIST, GitHubApi.JSON));
    }

    /** The newest Release that is newer than the running version, may be offered to it and has a file that fits. */
    public Optional<Release> newerThan(Version running, Installation installation) throws IOException {
        return newerThan(source.releases(), running, installation);
    }

    /** The same, from the answer of the API. */
    static Optional<Release> newerThan(String answer, Version running, Installation installation) {
        Object parsed;
        try {
            parsed = Json.parse(answer);
        } catch (IllegalArgumentException notJson) {
            return Optional.empty();
        }
        if (!(parsed instanceof List<?> releases)) {
            return Optional.empty();
        }
        return releases.stream().flatMap(release -> offered(release, running, installation).stream())
                .max(Comparator.comparing(Release::version));
    }

    /** One Release of the list, when it is newer than the running version, may be offered to it and has a file that fits. */
    private static Optional<Release> offered(Object entry, Version running, Installation installation) {
        if (!(entry instanceof Map<?, ?> release) || !(release.get("tag_name") instanceof String tag)
                || Boolean.TRUE.equals(release.get("draft"))) {
            return Optional.empty();
        }
        Optional<Version> version = Version.of(tag)
                .filter(v -> v.isNewerThan(running) && (running.preRelease() || !v.preRelease()));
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

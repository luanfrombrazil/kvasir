package io.github.luanfrombrazil.kvasir.update;

import io.github.luanfrombrazil.kvasir.net.Http;
import io.github.luanfrombrazil.kvasir.system.OperatingSystem;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The update of the app: whether GitHub has a newer Release, and its download when the person
 * asks for it. Nothing is downloaded on its own.
 */
public final class AppUpdate {

    /** The version the launcher of jpackage gives the app; absent when it runs from Maven. */
    static final String VERSION_PROPERTY = "jpackage.app-version";
    private static final Duration DOWNLOAD = Duration.ofMinutes(10);

    private final Version running;
    private final Installation installation;
    private final Releases releases;

    public AppUpdate(Version running, Installation installation, Releases releases) {
        this.running = running;
        this.installation = installation;
        this.releases = releases;
    }

    /** The update of this copy of the app; empty when it runs from Maven or cannot update itself. */
    public static Optional<AppUpdate> ofThisApp() {
        Releases releases = Releases.ofGitHub();
        return Version.of(System.getProperty(VERSION_PROPERTY)).flatMap(running ->
                Installation.of(OperatingSystem.current(), System::getenv, Path.of(System.getProperty("java.io.tmpdir")))
                        .map(installation -> new AppUpdate(running, installation, releases)));
    }

    /** The version running now. */
    public Version running() {
        return running;
    }

    /** The latest Release when it is newer than this version. */
    public Optional<Release> check() throws IOException {
        return releases.newerThan(running, installation);
    }

    /**
     * Downloads the Release and puts it in place.
     *
     * @return the command to run once the app has closed
     */
    public List<String> download(Release release) throws IOException {
        Path file = installation.downloadTo(release);
        try {
            Http.ok(Http.request(release.url()).timeout(DOWNLOAD).header("User-Agent", "Kvasir").GET().build(),
                    HttpResponse.BodyHandlers.ofFile(file));
            return installation.put(file);
        } catch (IOException e) {
            Files.deleteIfExists(file);
            throw e;
        }
    }
}

package io.github.luanfrombrazil.kvasir.update;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The newest Release is offered only when newer, with the file of this system; a pre-release
 * only to a pre-release.
 */
class ReleasesTest {

    private static final String ANSWER = """
            [{"tag_name": "v0.3", "name": "Kvasir v0.3", "assets": [
              {"name": "Kvasir-0.3.exe", "browser_download_url": "https://github.com/luanfrombrazil/kvasir/releases/download/v0.3/Kvasir-0.3.exe"},
              {"name": "Kvasir-0.3-x86_64.AppImage", "browser_download_url": "https://github.com/luanfrombrazil/kvasir/releases/download/v0.3/Kvasir-0.3-x86_64.AppImage"}
            ]}]""";
    private static final Installation APP_IMAGE = new Installation.AppImage(Path.of("/home/a/Kvasir.AppImage"));
    private static final Installation WINDOWS = new Installation.WindowsSetup(Path.of("/tmp"));

    private static Version v(String text) {
        return Version.of(text).orElseThrow();
    }

    @Test
    void eachSystemGetsItsFile() {
        Release linux = Releases.newerThan(ANSWER, v("0.2"), APP_IMAGE).orElseThrow();
        assertEquals("Kvasir-0.3-x86_64.AppImage", linux.fileName());
        assertEquals(v("0.3"), linux.version());
        assertEquals("https://github.com/luanfrombrazil/kvasir/releases/download/v0.3/Kvasir-0.3-x86_64.AppImage", linux.url());
        assertEquals("Kvasir-0.3.exe", Releases.newerThan(ANSWER, v("0.2"), WINDOWS).orElseThrow().fileName());
    }

    @Test
    void theSameOrAnOlderVersionIsNotOffered() {
        assertEquals(Optional.empty(), Releases.newerThan(ANSWER, v("0.3"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan(ANSWER, v("1.0"), WINDOWS));
    }

    @Test
    void aReleaseWithoutTheFileOrAnOddAnswerIsNotOffered() {
        String onlyWindows = """
                [{"tag_name": "v0.3", "assets": [{"name": "Kvasir-0.3.exe", "browser_download_url": "https://x/Kvasir-0.3.exe"}]}]""";
        assertEquals(Optional.empty(), Releases.newerThan(onlyWindows, v("0.2"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan("[{\"tag_name\": \"nightly\", \"assets\": []}]", v("0.2"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan("[]", v("0.2"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan("{\"message\": \"Not Found\"}", v("0.2"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan("<html>", v("0.2"), APP_IMAGE));
    }

    private static String release(String tag, boolean draft) {
        String version = tag.substring(1);
        return """
                {"tag_name": "%s", "draft": %s, "assets": [{"name": "Kvasir-%s.exe", "browser_download_url": "https://x/%s.exe"}]}"""
                .formatted(tag, draft, version, version);
    }

    private static String list(String... releases) {
        return "[" + String.join(",", releases) + "]";
    }

    @Test
    void theNewestOfTheListIsOfferedWhereverItIs() {
        String answer = list(release("v0.2", false), release("v0.4", false), release("v0.3", false));
        assertEquals(v("0.4"), Releases.newerThan(answer, v("0.1"), WINDOWS).orElseThrow().version());
    }

    @Test
    void aPreReleaseIsOfferedOnlyToAPreRelease() {
        String answer = list(release("v0.2-alpha", false), release("v0.1", false));
        assertEquals(v("0.2-alpha"), Releases.newerThan(answer, v("0.1-alpha"), WINDOWS).orElseThrow().version());
        assertEquals(Optional.empty(), Releases.newerThan(answer, v("0.1"), WINDOWS));
        assertEquals(v("0.1"), Releases.newerThan(list(release("v0.1", false)), v("0.1-alpha"), WINDOWS)
                .orElseThrow().version());
        assertEquals("Kvasir-0.2-alpha.exe", Releases.newerThan(answer, v("0.1-alpha"), WINDOWS).orElseThrow().fileName());
    }

    @Test
    void aDraftIsNotOffered() {
        String answer = list(release("v0.3", true), release("v0.2", false));
        assertEquals(v("0.2"), Releases.newerThan(answer, v("0.1"), WINDOWS).orElseThrow().version());
    }
}

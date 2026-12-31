package io.github.luanfrombrazil.kvasir.update;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The latest Release is offered only when newer, and with the file of this system. */
class ReleasesTest {

    private static final String ANSWER = """
            {"tag_name": "v0.3", "name": "Kvasir v0.3", "assets": [
              {"name": "Kvasir-0.3.exe", "browser_download_url": "https://github.com/luanfrombrazil/kvasir/releases/download/v0.3/Kvasir-0.3.exe"},
              {"name": "Kvasir-0.3-x86_64.AppImage", "browser_download_url": "https://github.com/luanfrombrazil/kvasir/releases/download/v0.3/Kvasir-0.3-x86_64.AppImage"}
            ]}""";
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
                {"tag_name": "v0.3", "assets": [{"name": "Kvasir-0.3.exe", "browser_download_url": "https://x/Kvasir-0.3.exe"}]}""";
        assertEquals(Optional.empty(), Releases.newerThan(onlyWindows, v("0.2"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan("{\"tag_name\": \"nightly\", \"assets\": []}", v("0.2"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan("{\"message\": \"Not Found\"}", v("0.2"), APP_IMAGE));
        assertEquals(Optional.empty(), Releases.newerThan("<html>", v("0.2"), APP_IMAGE));
    }
}

package io.github.luanfrombrazil.kvasir.update;

import io.github.luanfrombrazil.kvasir.system.OperatingSystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each system updates in its own way; where the app cannot update itself, nothing is offered. */
class InstallationTest {

    @TempDir
    Path folder;

    @Test
    void eachSystemHasItsInstallation() {
        Path temp = Path.of("/tmp");
        assertEquals(Optional.of(new Installation.WindowsSetup(temp)),
                Installation.of(OperatingSystem.WINDOWS, OperatingSystem.env(Map.of()), temp));
        assertEquals(Optional.of(new Installation.AppImage(Path.of("/home/a/Kvasir-0.1-x86_64.AppImage"))),
                Installation.of(OperatingSystem.LINUX,
                        OperatingSystem.env(Map.of("APPIMAGE", "/home/a/Kvasir-0.1-x86_64.AppImage")), temp));
        // Run from Maven or from a folder, Linux has no AppImage to swap.
        assertEquals(Optional.empty(), Installation.of(OperatingSystem.LINUX, OperatingSystem.env(Map.of()), temp));
        assertEquals(Optional.empty(), Installation.of(OperatingSystem.MAC, OperatingSystem.env(Map.of()), temp));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void theNewAppImageTakesThePlaceOfTheRunningOne() throws Exception {
        Path running = Files.writeString(folder.resolve("Kvasir-0.1-x86_64.AppImage"), "old");
        Installation.AppImage installation = new Installation.AppImage(running);
        Release release = new Release(Version.of("v0.2").orElseThrow(), "Kvasir-0.2-x86_64.AppImage", "https://x");
        Path downloaded = installation.downloadTo(release);
        assertEquals(folder, downloaded.getParent());
        Files.writeString(downloaded, "new");

        assertEquals(List.of(running.toString()), installation.put(downloaded));
        assertEquals("new", Files.readString(running));
        assertTrue(Files.isExecutable(running));
        assertFalse(Files.exists(downloaded));
    }

    @Test
    void theInstallerOfWindowsRunsFromWhereItWasDownloaded() {
        Installation.WindowsSetup installation = new Installation.WindowsSetup(folder);
        Release release = new Release(Version.of("v0.2").orElseThrow(), "Kvasir-0.2.exe", "https://x");
        Path downloaded = installation.downloadTo(release);
        assertEquals(folder.resolve("Kvasir-0.2.exe"), downloaded);
        assertEquals(List.of(downloaded.toString()), installation.put(downloaded));
    }
}

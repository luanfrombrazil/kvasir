package io.github.luanfrombrazil.secondbrain.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperatingSystemTest {

    @TempDir
    Path home;

    @Test
    void theNameOfTheSystemSaysWhichItIs() {
        assertEquals(OperatingSystem.WINDOWS, OperatingSystem.of("Windows 11"));
        assertEquals(OperatingSystem.MAC, OperatingSystem.of("Mac OS X"));
        assertEquals(OperatingSystem.LINUX, OperatingSystem.of("Linux"));
        assertEquals(OperatingSystem.LINUX, OperatingSystem.of("FreeBSD"));
    }

    @Test
    void programsEndInExeOnlyOnWindows() {
        assertEquals("tectonic.exe", OperatingSystem.WINDOWS.executable("tectonic"));
        assertEquals("tectonic", OperatingSystem.LINUX.executable("tectonic"));
        assertEquals("tectonic", OperatingSystem.MAC.executable("tectonic"));
    }

    @Test
    void eachSystemKeepsTheConfigInItsOwnPlace() {
        assertEquals(Path.of("C:/Users/l/AppData/Roaming", "SecondBrain"),
                OperatingSystem.WINDOWS.configFolder(OperatingSystem.env(Map.of("APPDATA", "C:/Users/l/AppData/Roaming")), home));
        assertEquals(home.resolve(".config/SecondBrain"), OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of()), home));
        assertEquals(Path.of("/x/cfg/SecondBrain"),
                OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of("XDG_CONFIG_HOME", "/x/cfg")), home));
        assertEquals(home.resolve("Library/Application Support/SecondBrain"),
                OperatingSystem.MAC.configFolder(OperatingSystem.env(Map.of()), home));
    }

    @Test
    void theOldFolderCountsUntilTheNewOneExists() throws Exception {
        Files.createDirectories(home.resolve(".secondbrain"));
        assertEquals(home.resolve(".secondbrain"), OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of()), home));
        Files.createDirectories(home.resolve(".config/SecondBrain"));
        assertEquals(home.resolve(".config/SecondBrain"), OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of()), home));
    }

    @Test
    void showingInTheFolderUsesTheFileManagerOfEachSystem() {
        Path file = home.resolve("nota.tex");
        assertEquals("explorer.exe", OperatingSystem.WINDOWS.showInFolderCommands(file).get(0).get(0));
        assertEquals(java.util.List.of("open", "-R", file.toString()), OperatingSystem.MAC.showInFolderCommands(file).get(0));
        var linux = OperatingSystem.LINUX.showInFolderCommands(file);
        assertTrue(linux.get(0).contains("org.freedesktop.FileManager1.ShowItems"));
        assertTrue(linux.get(0).contains("array:string:" + file.toUri()));
        assertEquals(java.util.List.of("xdg-open", home.toString()), linux.get(1));
        assertEquals(java.util.List.of("xdg-open", "https://x.org"), OperatingSystem.LINUX.openCommand("https://x.org"));
    }
}

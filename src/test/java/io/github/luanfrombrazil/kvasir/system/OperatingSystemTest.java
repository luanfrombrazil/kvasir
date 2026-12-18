package io.github.luanfrombrazil.kvasir.system;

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
        assertEquals(Path.of("C:/Users/l/AppData/Roaming", "Kvasir"),
                OperatingSystem.WINDOWS.configFolder(OperatingSystem.env(Map.of("APPDATA", "C:/Users/l/AppData/Roaming")), home));
        assertEquals(home.resolve(".config/Kvasir"), OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of()), home));
        assertEquals(Path.of("/x/cfg/Kvasir"),
                OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of("XDG_CONFIG_HOME", "/x/cfg")), home));
        assertEquals(home.resolve("Library/Application Support/Kvasir"),
                OperatingSystem.MAC.configFolder(OperatingSystem.env(Map.of()), home));
    }

    @Test
    void theFolderOfTheOldNameBecomesTheNewOne() throws Exception {
        Path old = Files.createDirectories(home.resolve(".config/SecondBrain"));
        Files.writeString(old.resolve("user.yaml"), "mcpOn: \"true\"\n");
        Path folder = OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of()), home);
        assertEquals(home.resolve(".config/Kvasir"), folder);
        assertEquals("mcpOn: \"true\"\n", Files.readString(folder.resolve("user.yaml")));
        assertTrue(Files.notExists(old));

    }

    @Test
    void theOlderHiddenFolderBecomesTheNewOneToo() throws Exception {
        Path older = Files.createDirectories(home.resolve(".secondbrain"));
        Files.writeString(older.resolve("user.yaml"), "x: 1\n");
        Path folder = OperatingSystem.LINUX.configFolder(OperatingSystem.env(Map.of()), home);
        assertEquals(home.resolve(".config/Kvasir"), folder);
        assertEquals("x: 1\n", Files.readString(folder.resolve("user.yaml")));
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

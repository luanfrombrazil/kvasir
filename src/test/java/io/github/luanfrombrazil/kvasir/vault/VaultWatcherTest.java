package io.github.luanfrombrazil.kvasir.vault;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VaultWatcherTest {

    @TempDir
    Path root;

    private static boolean waitFor(Set<Path> seen, Path path) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (seen.contains(path)) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    @Test
    void seesChangesInNotesAndInNewFoldersButNotInTheAppFolder() throws Exception {
        Files.createDirectories(root.resolve(".kvasir"));
        Files.createDirectories(root.resolve("trilha"));
        Set<Path> seen = ConcurrentHashMap.newKeySet();
        try (VaultWatcher watcher = new VaultWatcher(root, seen::add)) {
            Path note = root.resolve("trilha/nota.tex");
            Files.writeString(note, "x");
            assertTrue(waitFor(seen, note));

            Path inner = root.resolve("trilha/nota");
            Files.createDirectories(inner);
            assertTrue(waitFor(seen, inner));
            Thread.sleep(300);
            Path innerNote = inner.resolve("interna.tex");
            Files.writeString(innerNote, "y");
            assertTrue(waitFor(seen, innerNote));

            Path own = root.resolve(".kvasir/settings.yaml");
            Files.writeString(own, "z");
            Thread.sleep(500);
            assertFalse(seen.contains(own));

            // The data of a track is seen too, so a git pull there is read again.
            Path card = root.resolve("trilha/.properties/cards/c1.yaml");
            Files.createDirectories(card.getParent());
            Thread.sleep(300);
            Files.writeString(card, "id: c1\n");
            assertTrue(waitFor(seen, card));
        }
    }

    @Test
    void theAppsOwnWritesAreToldApartFromOnesFromOutside() throws Exception {
        Path file = root.resolve("trilha/.properties/cards/c1.yaml");
        YamlFiles.write(file, new java.util.LinkedHashMap<>(java.util.Map.of("id", "c1")));
        assertFalse(YamlFiles.changedOutside(file), "the app's own write");
        Files.writeString(file, "id: c1\ntitle: De fora\n");
        assertTrue(YamlFiles.changedOutside(file), "a change from outside");
        YamlFiles.read(file);
        assertFalse(YamlFiles.changedOutside(file), "read again, it is known");
        YamlFiles.delete(file);
        assertFalse(YamlFiles.changedOutside(file), "deleted by the app");
        Path other = root.resolve("trilha/.properties/cards/c2.yaml");
        Files.writeString(other, "id: c2\n");
        assertTrue(YamlFiles.changedOutside(other), "a new card from outside");
    }
}

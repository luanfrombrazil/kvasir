package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A vault of the time the app was SecondBrain opens with all it had, now in .kvasir/. */
class NameMigrationTest {

    @TempDir
    Path root;

    @Test
    void theOldFolderOfTheAppBecomesTheNewOne() throws Exception {
        String trackId;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            trackId = track.id();
            vault.saveData("reading", java.util.Map.of("livro.pdf", java.util.Map.of("page", 3)));
        }
        // As it was before the new name.
        Files.move(root.resolve(".kvasir"), root.resolve(".secondbrain"));
        try (Vault vault = Vault.open(root)) {
            assertTrue(Files.notExists(root.resolve(".secondbrain")));
            assertTrue(Files.isDirectory(root.resolve(".kvasir")));
            assertEquals(trackId, vault.tracks().stream().filter(t -> t.name().equals("Cálculo")).findFirst().orElseThrow().id());
            assertTrue(vault.readData("reading").containsKey("livro.pdf"));
        }
    }
}

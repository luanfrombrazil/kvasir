package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A track from a git repository: a local one here, made with the git of the machine. */
class TrackCloneTest {

    @TempDir
    Path root;

    @TempDir
    Path away;

    private static void git(Path folder, String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("git", "-c", "user.name=t", "-c", "user.email=t@t", "-C", folder.toString()));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        process.getInputStream().readAllBytes();
        assertEquals(0, process.waitFor());
    }

    @Test
    void aZipOrARepositoryThatIsNoTrackLeavesNoFolderBehind() throws Exception {
        Path zip = away.resolve("nada.zip");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new java.util.zip.ZipEntry("leia.txt"));
            out.write("não é uma trilha".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
        }
        Path temporary = Files.createDirectories(root.resolve("temporaria"));
        assertThrows(java.io.IOException.class, () -> TrackPackage.unzip(zip, temporary));
        try {
            new ProcessBuilder("git", "--version").start().waitFor();
            assertThrows(java.io.IOException.class,
                    () -> TrackPackage.cloneRepository(away.resolve("sem-repositorio").toUri().toString(), temporary));
        } catch (java.io.IOException noGit) {
            // without git only the .zip is tried
        }
        try (var left = Files.list(temporary)) {
            assertEquals(List.of(), left.toList());
        }
    }

    @Test
    void aClonedRepositoryBecomesATrackWithItsGit() throws Exception {
        try {
            new ProcessBuilder("git", "--version").start().waitFor();
        } catch (java.io.IOException noGit) {
            Assumptions.abort("no git");
        }
        Path repository;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Física");
            vault.createCard(track, null, "Cinemática");
            repository = root.resolve(track.folder());
            git(repository, "init", "-q");
            git(repository, "add", "-A");
            git(repository, "commit", "-q", "-m", "trilha");
        }
        Path other = Files.createDirectories(away.resolve("outro"));
        try (Vault vault = Vault.open(other)) {
            Path folder = TrackPackage.cloneRepository(repository.toUri().toString(), away);
            Track track = vault.importTrack(folder);
            assertEquals("Física", track.name());
            assertEquals(1, track.cards().size());
            assertTrue(Files.isDirectory(other.resolve(track.folder()).resolve(".git")), "it stays a repository");
        }
    }

    @Test
    void aRepositoryThatIsNotThereSaysWhatGitSaid() {
        java.io.IOException error = org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class,
                () -> TrackPackage.cloneRepository(away.resolve("nada").toUri().toString(), away));
        assertTrue(error.getMessage().startsWith("O git não clonou: "), error.getMessage());
        assertTrue(error.getMessage().length() > "O git não clonou: ".length(), error.getMessage());
    }

    @Test
    void aLinkThatIsAnOptionIsRefused() {
        org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class,
                () -> TrackPackage.cloneRepository("--upload-pack=x", away));
    }
}

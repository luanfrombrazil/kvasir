package io.github.luanfrombrazil.secondbrain.versions;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The versions of the vault with the git of the system, against repositories in a temporary folder. */
class VaultVersionsTest {

    @TempDir
    Path temp;
    Path vault;
    Path track;

    @BeforeEach
    void vault() throws IOException {
        Assumptions.assumeTrue(Git.available(), "git is not installed");
        vault = Files.createDirectories(temp.resolve("acervo"));
        Files.createDirectories(vault.resolve(".secondbrain").resolve("library"));
        Files.writeString(vault.resolve(".secondbrain").resolve("library").resolve("livro.pdf"), "%PDF");
        Files.createDirectories(vault.resolve(".secondbrain").resolve("cache"));
        Files.writeString(vault.resolve(".secondbrain").resolve("cache").resolve("x.png"), "x");
        Files.writeString(vault.resolve(".secondbrain").resolve("settings.yaml"), "version: 2\n");
        track = Files.createDirectories(vault.resolve("matematica").resolve(".properties").resolve("cards")).getParent().getParent();
        Files.writeString(track.resolve(".properties").resolve("track.yaml"), "id: t1\nname: Matemática\n");
        Files.writeString(track.resolve(".properties").resolve("cards").resolve("c1.yaml"), "id: c1\n");
        Files.writeString(track.resolve("limites.md"), "# Limites\n");
    }

    private VaultVersions versions(Path root) {
        return new VaultVersions(root, () -> null, () -> "Teste");
    }

    private VaultVersions.Line line() {
        return line(track);
    }

    private static VaultVersions.Line line(Path folder) {
        return new VaultVersions.Line("t1", "Matemática", folder, Map.of("limites.md", "c1"));
    }

    private static String git(Path folder, String... arguments) throws IOException {
        return new Git(folder, null).check(arguments).strip();
    }

    @Test
    void startingMakesTheTrackASubmoduleAndLeavesTheBooksOut() throws IOException {
        VaultVersions versions = versions(vault);
        assertFalse(versions.started());
        versions.start(List.of(line()));
        assertTrue(versions.started());
        assertTrue(versions.registered(track));
        assertTrue(Files.readString(vault.resolve(".gitmodules")).contains("path = matematica"));
        String files = git(vault, "ls-files");
        assertFalse(files.contains("library"), files);
        assertFalse(files.contains("cache"), files);
        assertTrue(files.contains(".secondbrain/settings.yaml"), files);
        assertTrue(git(track, "ls-files").contains(".properties/cards/c1.yaml"));
        VaultVersions.Status status = versions.status(line(), false);
        assertEquals("Só neste computador", status.text());
        assertEquals(VaultVersions.Action.PUBLISH, status.action());
    }

    @Test
    void changesAreCountedByCardAndSaved() throws IOException {
        VaultVersions versions = versions(vault);
        versions.start(List.of(line()));
        Files.writeString(track.resolve("limites.md"), "# Limites\n\nmais");
        Files.writeString(track.resolve(".properties").resolve("cards").resolve("c1.yaml"), "id: c1\ntitle: x\n");
        Files.writeString(track.resolve(".properties").resolve("cards").resolve("c2.yaml"), "id: c2\n");
        Files.writeString(track.resolve("figura.png"), "png");
        VaultVersions.Status status = versions.status(line(), false);
        assertEquals(2, status.cards());
        assertEquals(1, status.files());
        assertEquals("2 cards alterados · 1 arquivo alterado · Só neste computador", status.text());
        assertEquals(VaultVersions.Action.SAVE, status.action());
        // Each file with what happened to it, the note and the card's file under the same card.
        List<String> lines = VersionsView.lines("t1", status.unsaved(), id -> id.equals("c1") ? "Limites" : null);
        assertTrue(lines.contains("Alterado · Limites · nota e propriedades · limites.md"), lines.toString());
        assertTrue(lines.contains("Novo · Card · propriedades"), lines.toString());
        assertTrue(lines.contains("Novo · figura.png · figura.png"), lines.toString());
        versions.save(line());
        assertFalse(versions.status(line(), false).changed());
        // The vault points at the new version of the track.
        assertEquals(git(track, "rev-parse", "HEAD"), git(vault, "ls-tree", "HEAD", "matematica").split("\\s+")[2]);
        assertFalse(versions.vaultStatus(false).changed());
    }

    @Test
    void publishSendAndDownloadBetweenTwoComputers() throws IOException {
        Path remote = temp.resolve("remoto-trilha.git");
        Path vaultRemote = temp.resolve("remoto-acervo.git");
        git(temp, "init", "-q", "--bare", "--initial-branch=main", remote.toString());
        git(temp, "init", "-q", "--bare", "--initial-branch=main", vaultRemote.toString());
        VaultVersions here = versions(vault);
        here.start(List.of(line()));
        here.publish(track, remote.toUri().toString());
        here.publish(vault, vaultRemote.toUri().toString());
        assertEquals("Sincronizado", here.status(line(), true).text());
        assertTrue(Files.readString(vault.resolve(".gitmodules")).contains(remote.toUri().toString()));

        // The other computer clones the vault and gets the track from its own repository.
        Path other = temp.resolve("outro");
        git(temp, "clone", "-q", vaultRemote.toUri().toString(), other.toString());
        VaultVersions there = versions(other);
        there.download(other);
        Path otherTrack = other.resolve("matematica");
        assertEquals("# Limites\n", Files.readString(otherTrack.resolve("limites.md")));

        // A change there comes here as news.
        Files.writeString(otherTrack.resolve("limites.md"), "# Limites\n\nde lá");
        there.save(line(otherTrack));
        VaultVersions.Status sending = there.status(line(otherTrack), false);
        assertEquals(VaultVersions.Action.SEND, sending.action());
        assertEquals(List.of(new VaultVersions.FileChange("limites.md", VaultVersions.Change.CHANGED, "c1", null)), sending.toSend());
        there.send(otherTrack);
        VaultVersions.Status news = here.status(line(), true);
        assertEquals(1, news.behind());
        assertEquals("1 novidade", news.text());
        assertEquals("limites.md", news.incoming().getFirst().path());
        here.download(track);
        assertEquals("# Limites\n\nde lá", Files.readString(track.resolve("limites.md")));
    }

    @Test
    void readsWhatGitSaysOfEachFile() {
        List<VaultVersions.FileChange> found = VaultVersions.porcelain(
                " M limites.md\n?? nova nota.tex\n D velha.tex\nR  a.tex -> b.tex\nA  .properties/cards/c9.yaml\n",
                Map.of("limites.md", "c1", "b.tex", "c2"));
        assertEquals(List.of(
                new VaultVersions.FileChange("limites.md", VaultVersions.Change.CHANGED, "c1", null),
                new VaultVersions.FileChange("nova nota.tex", VaultVersions.Change.NEW, null, null),
                new VaultVersions.FileChange("velha.tex", VaultVersions.Change.DELETED, null, null),
                new VaultVersions.FileChange("b.tex", VaultVersions.Change.RENAMED, "c2", "a.tex"),
                new VaultVersions.FileChange(".properties/cards/c9.yaml", VaultVersions.Change.NEW, "c9", null)), found);
        assertEquals(List.of(new VaultVersions.FileChange("b.tex", VaultVersions.Change.RENAMED, null, "a.tex"),
                        new VaultVersions.FileChange("x.md", VaultVersions.Change.DELETED, null, null)),
                VaultVersions.nameStatus("R100\ta.tex\tb.tex\nD\tx.md\n", Map.of()));
        assertEquals("Configuração da trilha", VersionsView.fileName(".properties/track.yaml"));
        assertEquals("Lista das trilhas", VersionsView.fileName(".gitmodules"));
    }

    @Test
    void aTrackMadeLaterIsAttachedAndADeletedOneForgotten() throws IOException {
        VaultVersions versions = versions(vault);
        versions.start(List.of(line()));
        Path physics = Files.createDirectories(vault.resolve("fisica").resolve(".properties"));
        Files.writeString(physics.resolve("track.yaml"), "id: t2\n");
        VaultVersions.Line second = new VaultVersions.Line("t2", "Física", physics.getParent(), Map.of());
        versions.attachNew(List.of(line(), second));
        assertTrue(versions.registered(physics.getParent()));

        TestFiles.delete(physics.getParent());
        versions.saveVault();
        assertFalse(versions.registered(physics.getParent()));
        assertFalse(Files.readString(vault.resolve(".gitmodules")).contains("fisica"));
    }

    @Test
    void theScreenShowsOneRowPerTrackAfterTheVault() throws Exception {
        VaultVersions versions = versions(vault);
        versions.start(List.of(line()));
        Files.writeString(track.resolve("limites.md"), "mudou");
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        java.util.concurrent.CompletableFuture<VersionsView> made = new java.util.concurrent.CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            VersionsView view = new VersionsView(versions, new VersionsView.Host() {
                @Override
                public List<VaultVersions.Line> lines() {
                    return List.of(line());
                }

                @Override
                public void importTrack() {
                }

                @Override
                public java.util.Optional<String> publishLink(String name) {
                    return java.util.Optional.empty();
                }

                @Override
                public void changed(String trackId) {
                }
            });
            new javafx.scene.Scene(view, 900, 600);
            view.refresh(false);
            made.complete(view);
        });
        VersionsView view = made.get(30, java.util.concurrent.TimeUnit.SECONDS);
        List<VersionsView.Row> rows = List.of();
        for (int i = 0; i < 100 && rows.isEmpty(); i++) {
            Thread.sleep(100);
            java.util.concurrent.CompletableFuture<List<VersionsView.Row>> now = new java.util.concurrent.CompletableFuture<>();
            javafx.application.Platform.runLater(() -> now.complete(view.rows()));
            rows = now.get(10, java.util.concurrent.TimeUnit.SECONDS);
        }
        assertEquals(2, rows.size());
        assertEquals("Acervo geral", rows.get(0).name());
        assertEquals("Matemática", rows.get(1).name());
        assertEquals(VaultVersions.Action.SAVE, rows.get(1).status().action());
        assertEquals("1 card alterado · Só neste computador", rows.get(1).status().text());
    }

    @Test
    void theWordsOfTheRows() {
        assertEquals("Sincronizado", new VaultVersions.Status(0, 0, 0, 0, true, null).text());
        assertEquals("3 novidades", new VaultVersions.Status(0, 0, 0, 3, true, null).text());
        assertEquals(VaultVersions.Action.DOWNLOAD, new VaultVersions.Status(0, 0, 0, 3, true, null).action());
        assertEquals("1 card alterado", new VaultVersions.Status(1, 0, 0, 0, true, null).text());
        assertTrue(VaultVersions.message(new VaultVersions.Status(5, 0, 0, 0, true, null)).endsWith(": 5 cards alterados"));
    }

    /** Deletes a folder with git's read-only files in it. */
    static final class TestFiles {
        static void delete(Path folder) throws IOException {
            try (var files = Files.walk(folder)) {
                for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    file.toFile().setWritable(true);
                    Files.delete(file);
                }
            }
        }
    }
}

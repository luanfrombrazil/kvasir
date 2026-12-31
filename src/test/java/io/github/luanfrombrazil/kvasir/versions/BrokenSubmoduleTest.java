package io.github.luanfrombrazil.kvasir.versions;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The vault lists a track whose link opens nowhere from this computer (a ./historia of another
 * machine): Baixar brings the rest, says which track did not come and the app reads what came;
 * Sincronizar tudo goes on and sends the vault.
 */
class BrokenSubmoduleTest {

    @TempDir
    Path temp;
    Path remote;

    @BeforeEach
    void vaultWithABrokenTrack() throws IOException {
        Assumptions.assumeTrue(Git.available(), "git is not installed");
        remote = brokenVault(temp);
    }

    /** A vault published with its track and a second track whose link opens nowhere; its remote. */
    static Path brokenVault(Path temp) throws IOException {
        Path vault = Files.createDirectories(temp.resolve("acervo"));
        Files.createDirectories(vault.resolve(".kvasir"));
        Files.writeString(vault.resolve(".kvasir").resolve("settings.yaml"), "version: 2\n");
        Path track = Files.createDirectories(vault.resolve("matematica").resolve(".properties"));
        Files.writeString(track.resolve("track.yaml"), "id: t1\nname: Matemática\n");
        Files.writeString(vault.resolve("matematica").resolve("limites.md"), "# Limites\n");
        Path trackRemote = temp.resolve("remoto-trilha.git");
        Path remote = temp.resolve("remoto-acervo.git");
        git(temp, "init", "-q", "--bare", "--initial-branch=main", trackRemote.toString());
        git(temp, "init", "-q", "--bare", "--initial-branch=main", remote.toString());
        VaultVersions here = new VaultVersions(vault, () -> null, () -> "Teste");
        here.start(List.of(line(vault)));
        here.publish(vault.resolve("matematica"), trackRemote.toUri().toString());
        here.publish(vault, remote.toUri().toString());
        String version = git(vault.resolve("matematica"), "rev-parse", "HEAD");
        Files.writeString(vault.resolve(".gitmodules"), Files.readString(vault.resolve(".gitmodules"))
                + "[submodule \"historia\"]\n\tpath = historia\n\turl = ./historia\n");
        git(vault, "update-index", "--add", "--cacheinfo", "160000," + version + ",historia");
        git(vault, "add", ".gitmodules");
        git(vault, "-c", "user.name=Teste", "-c", "user.email=teste@example.com", "commit", "-q", "-m", "historia");
        git(vault, "push", "-q");
        return remote;
    }

    @Test
    void baixarBringsTheRestSaysTheTrackAndTheAppReadsWhatCame() throws Exception {
        Path other = temp.resolve("outro");
        git(temp, "clone", "-q", remote.toUri().toString(), other.toString());
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        List<String> changed = new CopyOnWriteArrayList<>();
        CompletableFuture<VersionsView> ended = new CompletableFuture<>();
        VersionsView[] view = new VersionsView[1];
        Platform.runLater(() -> {
            try {
                view[0] = new VersionsView(new VaultVersions(other, () -> null, () -> "Teste"), new VersionsView.Host() {
                    @Override
                    public List<VaultVersions.Line> lines() {
                        return List.of(line(other));
                    }

                    @Override
                    public void importTrack() {
                    }

                    @Override
                    public Optional<String> publishLink(String name) {
                        return Optional.empty();
                    }

                    @Override
                    public void changed(String trackId) {
                        changed.add(String.valueOf(trackId));
                    }

                    @Override
                    public void gitDone() {
                        // The note is written right after this, in the same turn of the screen.
                        Platform.runLater(() -> ended.complete(view[0]));
                    }
                });
                new Scene(view[0], 900, 600);
                view[0].show(List.of(new VersionsView.Row(null, "Acervo geral",
                        new VaultVersions.Status(0, 0, 0, 1, true, null))));
                view[0].applyCss();
                view[0].layout();
                view[0].lookupAll(".button").stream().filter(n -> n instanceof Button b && b.getText().equals("Baixar"))
                        .map(Button.class::cast).findFirst().orElseThrow().fire();
            } catch (Throwable e) {
                ended.completeExceptionally(e);
            }
        });
        VersionsView done = ended.get(60, TimeUnit.SECONDS);
        assertEquals("# Limites\n", Files.readString(other.resolve("matematica").resolve("limites.md")),
                "the track that could come did not");
        assertEquals(List.of("null"), changed, "the app did not read what came");
        CompletableFuture<List<String>> texts = new CompletableFuture<>();
        Platform.runLater(() -> {
            done.applyCss();
            texts.complete(labels(done));
        });
        assertTrue(texts.get(10, TimeUnit.SECONDS).stream().anyMatch(t -> t.contains("historia")),
                "the track that did not come was not said");
    }

    @Test
    void sincronizarTudoGoesOnAndSendsTheVault() throws IOException {
        Path other = temp.resolve("outro");
        git(temp, "clone", "-q", remote.toUri().toString(), other.toString());
        // News of the first computer, and a change of this one, so both ways have something.
        Path first = temp.resolve("acervo");
        Files.writeString(first.resolve(".kvasir").resolve("settings.yaml"), "version: 2\ntheme: dark\n");
        git(first, "-c", "user.name=Teste", "-c", "user.email=teste@example.com", "commit", "-q", "-m", "tema",
                "--", ".kvasir/settings.yaml");
        git(first, "push", "-q");
        Files.writeString(other.resolve("leia.txt"), "daqui\n");
        Map<String, String> failed = new VaultVersions(other, () -> null, () -> "Teste").syncAll(List.of());
        assertTrue(failed.getOrDefault("", "").contains("historia"), failed.toString());
        assertEquals(git(other, "rev-parse", "HEAD"), git(other, "rev-parse", "@{u}"), "the vault was not sent");
        assertTrue(Files.readString(other.resolve(".kvasir").resolve("settings.yaml")).contains("dark"),
                "the news did not come");
    }

    private static List<String> labels(Node root) {
        return root.lookupAll(".label").stream().filter(Label.class::isInstance).map(n -> ((Label) n).getText())
                .filter(t -> t != null).toList();
    }

    static VaultVersions.Line line(Path vault) {
        return new VaultVersions.Line("t1", "Matemática", vault.resolve("matematica"), Map.of("limites.md", "c1"));
    }

    static String git(Path folder, String... arguments) throws IOException {
        return new Git(folder, null).check(arguments).strip();
    }
}

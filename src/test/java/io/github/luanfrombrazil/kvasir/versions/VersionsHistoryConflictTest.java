package io.github.luanfrombrazil.kvasir.versions;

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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The history of a track, going back to a version, the conflicts of Baixar and the news of an author. */
class VersionsHistoryConflictTest {

    @TempDir
    Path temp;
    Path vault;
    Path track;

    @BeforeEach
    void vault() throws IOException {
        Assumptions.assumeTrue(Git.available(), "git is not installed");
        vault = Files.createDirectories(temp.resolve("acervo"));
        Files.createDirectories(vault.resolve(".kvasir"));
        Files.writeString(vault.resolve(".kvasir").resolve("settings.yaml"), "version: 2\n");
        track = Files.createDirectories(vault.resolve("matematica").resolve(".properties").resolve("cards")).getParent().getParent();
        Files.writeString(track.resolve(".properties").resolve("track.yaml"), "id: t1\nname: Matemática\n");
        Files.writeString(track.resolve(".properties").resolve("cards").resolve("c1.yaml"), "id: c1\ntitle: Limites\n");
        Files.writeString(track.resolve(".properties").resolve("cards").resolve("c2.yaml"), "id: c2\ntitle: Séries\n");
        Files.writeString(track.resolve("limites.md"), "# Limites\n");
        Files.writeString(track.resolve("series.md"), "# Séries\n");
    }

    private static VaultVersions versions(Path root) {
        return new VaultVersions(root, () -> null, () -> "Teste");
    }

    private static VaultVersions.Line line(Path folder) {
        return new VaultVersions.Line("t1", "Matemática", folder, Map.of("limites.md", "c1", "series.md", "c2"));
    }

    private static String git(Path folder, String... arguments) throws IOException {
        return new Git(folder, null).check(arguments).strip();
    }

    @Test
    void goingBackToAVersionSavesItAsANewOne() throws IOException {
        VaultVersions versions = versions(vault);
        versions.start(List.of(line(track)));
        Files.writeString(track.resolve("limites.md"), "# Limites\n\nsegunda");
        Files.writeString(track.resolve("novo.md"), "novo");
        versions.save(line(track));
        List<VaultVersions.Version> history = versions.history(track, 10);
        assertEquals(2, history.size());
        assertTrue(history.getFirst().message().startsWith("Versão de"), history.getFirst().message());

        Files.writeString(track.resolve("limites.md"), "sem salvar");
        assertThrows(IOException.class, () -> versions.restore(line(track), history.get(1)));
        git(track, "checkout", "--", "limites.md");

        versions.restore(line(track), history.get(1));
        assertEquals("# Limites\n", Files.readString(track.resolve("limites.md")));
        assertFalse(Files.exists(track.resolve("novo.md")));
        assertEquals(3, versions.history(track, 10).size());
        assertTrue(versions.history(track, 10).getFirst().message().startsWith("Volta à versão de"));
        assertFalse(versions.status(line(track), false).changed());
    }

    /** This computer and another, with the track published in a bare repository. */
    private Path published() throws IOException {
        Path remote = temp.resolve("remoto.git");
        git(temp, "init", "-q", "--bare", "--initial-branch=main", remote.toString());
        versions(vault).start(List.of(line(track)));
        versions(vault).publish(track, remote.toUri().toString());
        Path other = temp.resolve("outro");
        git(temp, "clone", "-q", remote.toUri().toString(), other.toString());
        return other;
    }

    @Test
    void theSameCardChangedOnBothSidesWaitsForAChoice() throws IOException {
        Path other = published();
        VaultVersions versions = versions(vault);
        Files.writeString(other.resolve("limites.md"), "# Limites\n\nde lá");
        Files.writeString(other.resolve("series.md"), "# Séries\n\nde lá");
        Files.writeString(other.resolve(".properties/cards/c2.yaml"), "id: c2\ntitle: Séries de lá\n");
        git(other, "add", "-A");
        git(other, "-c", "user.name=O", "-c", "user.email=o@x", "commit", "-q", "-m", "lá");
        git(other, "push", "-q");
        Files.writeString(track.resolve("limites.md"), "# Limites\n\ndaqui");
        Files.writeString(track.resolve(".properties/cards/c2.yaml"), "id: c2\ntitle: Séries daqui\n");
        versions.save(line(track));

        VaultVersions.ConflictsFound found = assertThrows(VaultVersions.ConflictsFound.class,
                () -> versions.download(line(track), id -> id.equals("c1") ? "Limites" : "Séries"));
        List<VaultVersions.Conflict> conflicts = found.conflicts();
        assertEquals(java.util.Set.of("c1", "c2"), conflicts.stream().map(VaultVersions.Conflict::cardId).collect(java.util.stream.Collectors.toSet()));
        VaultVersions.Conflict limits = conflicts.stream().filter(c -> c.cardId().equals("c1")).findFirst().orElseThrow();
        assertEquals("Limites", limits.name());
        // Nothing changed while the choice waits.
        assertEquals("# Limites\n\ndaqui", Files.readString(track.resolve("limites.md")));
        List<VaultVersions.Sides> sides = versions.sides(line(track), limits);
        assertEquals("# Limites\n\ndaqui", sides.getFirst().mine());
        assertEquals("# Limites\n\nde lá", sides.getFirst().theirs());

        assertThrows(IOException.class, () -> versions.resolve(line(track), Map.of("c1", VaultVersions.Side.MINE), conflicts));
        versions.resolve(line(track), Map.of("c1", VaultVersions.Side.MINE, "c2", VaultVersions.Side.THEIRS), conflicts);
        assertEquals("# Limites\n\ndaqui", Files.readString(track.resolve("limites.md")));
        assertEquals("id: c2\ntitle: Séries de lá\n", Files.readString(track.resolve(".properties/cards/c2.yaml")));
        assertEquals("# Séries\n\nde lá", Files.readString(track.resolve("series.md")), "what only there changed comes");
        assertFalse(versions.status(line(track), false).changed());
        assertEquals(0, versions.status(line(track), false).behind());
    }

    @Test
    void theNewsOfAnAuthorKeepTheCardsTheUserChanged() throws IOException {
        Path author = published();
        VaultVersions versions = versions(vault);
        VaultVersions.markFromAuthor(track);
        assertTrue(versions.fromAuthor(track));
        Files.writeString(author.resolve("limites.md"), "# Limites\n\ndo autor");
        Files.writeString(author.resolve("series.md"), "# Séries\n\ndo autor");
        Files.delete(author.resolve(".properties/cards/c2.yaml"));
        git(author, "add", "-A");
        git(author, "-c", "user.name=A", "-c", "user.email=a@x", "commit", "-q", "-m", "autor");
        git(author, "push", "-q");
        Files.writeString(track.resolve("limites.md"), "# Limites\n\nminha");
        versions.save(line(track));

        List<VaultVersions.Suggestion> suggestions = versions.downloadFromAuthor(line(track), id -> null);
        assertEquals("# Limites\n\nminha", Files.readString(track.resolve("limites.md")), "the user's card stays");
        assertEquals("# Séries\n\ndo autor", Files.readString(track.resolve("series.md")), "an untouched card is updated");
        assertFalse(Files.exists(track.resolve(".properties/cards/c2.yaml")));
        assertEquals(1, suggestions.size());
        assertEquals("c1", suggestions.getFirst().cardId());
        assertEquals("# Limites\n\ndo autor", suggestions.getFirst().files().get("limites.md"));
        assertEquals(0, versions.status(line(track), false).behind());
        assertEquals(VaultVersions.Action.NONE, versions.status(line(track), false).action(),
                "the user's versions of an author's track are not sent");
        assertNull(versions.history(track, 1).getFirst().message().equals("Novidades do autor") ? null : "x");
    }

    @Test
    void aShallowCloneOfTheAuthorGetsItsNewsToo() throws IOException {
        Path remote = temp.resolve("autor.git");
        git(temp, "init", "-q", "--bare", "--initial-branch=main", remote.toString());
        Path author = temp.resolve("autor");
        git(temp, "clone", "-q", remote.toUri().toString(), author.toString());
        Files.writeString(author.resolve("limites.md"), "# Limites\n");
        Files.writeString(author.resolve("series.md"), "# Séries\n");
        git(author, "add", "-A");
        git(author, "-c", "user.name=A", "-c", "user.email=a@x", "commit", "-q", "-m", "1");
        Files.writeString(author.resolve("series.md"), "# Séries\n\n2");
        git(author, "-c", "user.name=A", "-c", "user.email=a@x", "commit", "-q", "-am", "2");
        git(author, "push", "-q", "origin", "HEAD:main");

        Path mine = temp.resolve("minha");
        git(temp, "clone", "-q", "--depth", "1", remote.toUri().toString(), mine.toString());
        VaultVersions.markFromAuthor(mine);
        VaultVersions versions = versions(mine);
        Files.writeString(mine.resolve("limites.md"), "# Limites\n\nminha");
        versions.save(line(mine));
        Files.writeString(author.resolve("limites.md"), "# Limites\n\ndo autor");
        Files.writeString(author.resolve("series.md"), "# Séries\n\n3");
        git(author, "-c", "user.name=A", "-c", "user.email=a@x", "commit", "-q", "-am", "3");
        git(author, "push", "-q");

        List<VaultVersions.Suggestion> suggestions = versions.downloadFromAuthor(line(mine), id -> null);
        assertEquals("# Limites\n\nminha", Files.readString(mine.resolve("limites.md")));
        assertEquals("# Séries\n\n3", Files.readString(mine.resolve("series.md")));
        assertEquals(List.of("c1"), suggestions.stream().map(VaultVersions.Suggestion::cardId).toList());
    }
}

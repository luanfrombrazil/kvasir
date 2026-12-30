package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The vault tells its own writes from changes another program made (a git pull, a sync). */
class ChangedOutsideTest {

    @TempDir
    Path root;

    private Path cardFile(Track track, Card card) {
        return root.resolve(track.folder()).resolve(".properties/cards/" + card.id() + ".yaml");
    }

    @Test
    void theVaultsOwnWritesAreNotChangesFromOutside() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            Path file = cardFile(track, card);
            assertFalse(vault.changedOutside(file), "created by the vault");
            card.setTitle("Limites laterais");
            vault.saveCard(track, card, null);
            assertFalse(vault.changedOutside(file), "saved by the vault");
            assertFalse(vault.changedOutside(root.resolve(track.folder()).resolve(".properties/track.yaml")));
        }
    }

    @Test
    void aChangeACreationAndADeletionFromOutsideAreSeen() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            Path file = cardFile(track, card);
            Files.writeString(file, Files.readString(file).replace("Limites", "De fora"));
            assertTrue(vault.changedOutside(file), "changed outside");
            Path other = file.resolveSibling("c-de-fora.yaml");
            Files.writeString(other, "id: c-de-fora\n");
            assertTrue(vault.changedOutside(other), "a new card from outside");
            Files.delete(file);
            assertTrue(vault.changedOutside(file), "deleted outside");
            assertFalse(vault.changedOutside(file.resolveSibling("nunca-existiu.yaml")), "never there");
        }
    }

    @Test
    void onlyLookingIntoAFolderDoesNotHideAChange() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Path file = root.resolve(track.folder()).resolve(".properties/track.yaml");
            Files.writeString(file, Files.readString(file) + "# de fora\n");
            // As readNewTracks does for every folder, while the change waits to be taken in.
            assertEquals(track.id(), Vault.trackId(root.resolve(track.folder())));
            vault.readNewTracks();
            assertTrue(vault.changedOutside(file), "a look into the file took the change as the vault's own");
        }
    }

    @Test
    void readingTheTrackAgainTakesInWhatChanged() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card kept = vault.createCard(track, null, "Limites");
            Card gone = vault.createCard(track, null, "Derivadas");
            Path keptFile = cardFile(track, kept);
            Path goneFile = cardFile(track, gone);
            Files.writeString(keptFile, Files.readString(keptFile).replace("Limites", "De fora"));
            Files.delete(goneFile);
            Track fresh = vault.reloadTrack(track);
            assertEquals(1, fresh.cards().size());
            assertFalse(vault.changedOutside(keptFile), "read again, it is the vault's");
            assertFalse(vault.changedOutside(goneFile), "gone, and the vault knows it");
        }
    }

    @Test
    void aTrackThatCannotBeReadAgainIsNotReadAgainAndAgain() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Path cards = cardFile(track, vault.createCard(track, null, "Limites"));
            Path trackFile = root.resolve(track.folder()).resolve(".properties/track.yaml");
            // A git pull outside left conflict marks in the track's file.
            Files.writeString(trackFile, "<<<<<<< HEAD\nname: a\n=======\nname: b\n>>>>>>> outro\n");
            assertTrue(vault.changedOutside(trackFile));
            org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class, () -> vault.reloadTrack(track));
            assertFalse(vault.changedOutside(trackFile), "the broken text was seen; only a new change counts");
            assertFalse(vault.changedOutside(cards), "the cards it had were not changed");
        }
    }

    @Test
    void aBrokenCardIsSeenOnceAndAgainWhenItIsFixed() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Path file = cardFile(track, vault.createCard(track, null, "Limites"));
            String good = Files.readString(file);
            Files.writeString(file, "id: [quebrado\n");
            assertTrue(vault.changedOutside(file));
            Track fresh = vault.reloadTrack(track);
            assertTrue(fresh.cards().isEmpty(), "the broken card is left out");
            assertFalse(vault.changedOutside(file), "seen as it is");
            Files.writeString(file, good);
            assertTrue(vault.changedOutside(file), "fixed outside: read again");
            assertEquals(1, vault.reloadTrack(fresh).cards().size());
        }
    }

    @Test
    void aReopenedVaultKnowsTheFilesItRead() throws Exception {
        Path file;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            file = cardFile(track, vault.createCard(track, null, "Limites"));
        }
        try (Vault vault = Vault.open(root)) {
            assertFalse(vault.changedOutside(file));
            Files.writeString(file, Files.readString(file) + "# de fora\n");
            assertTrue(vault.changedOutside(file));
        }
    }

    @Test
    void aDeletedTrackLeavesNothingToTakeIn() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Path file = cardFile(track, vault.createCard(track, null, "Limites"));
            Path trackFile = root.resolve(track.folder()).resolve(".properties/track.yaml");
            vault.deleteTrack(track);
            assertFalse(vault.changedOutside(file), "the vault took the track out itself");
            assertFalse(vault.changedOutside(trackFile));
            assertTrue(vault.trackOfProperties(file).isEmpty());
        }
    }

    @Test
    void eachFileIsMatchedToTheTrackWhoseDataItIs() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track first = vault.createTrack("Cálculo");
            Track second = vault.createTrack("História");
            Path data = root.resolve(second.folder()).resolve(".properties");
            assertEquals(second, vault.trackOfProperties(data.resolve("track.yaml")).orElseThrow());
            assertEquals(second, vault.trackOfProperties(data.resolve("cards/c1.yaml")).orElseThrow());
            assertEquals(first, vault.trackOfProperties(root.resolve(first.folder()).resolve(".properties/cards/x.yaml")).orElseThrow());
            assertTrue(vault.trackOfProperties(data.resolve("decks/d1.yaml")).isEmpty(), "the decks are read on their own");
            assertTrue(vault.trackOfProperties(root.resolve(second.folder()).resolve("nota.tex")).isEmpty());
            assertTrue(vault.trackOfProperties(root.resolve("solto.yaml")).isEmpty());
        }
    }
}

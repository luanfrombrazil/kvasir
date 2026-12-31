package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.vault.VaultWatcher;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The files of the vault that another program changed (a git pull, a sync, another editor): they
 * come in bursts, so the app waits for a short quiet moment and then takes them in at once. A track
 * whose data changed is read again, the graph is drawn again for the rest, and the open note is
 * told when its own file changed.
 */
final class OutsideChanges implements AutoCloseable {

    private final MainView main;
    private final Vault vault;
    private final Set<Path> pending = new LinkedHashSet<>();
    private final PauseTransition quiet = new PauseTransition(Duration.millis(300));
    private final VaultWatcher watcher;

    OutsideChanges(MainView main, Vault vault) throws IOException {
        this.main = main;
        this.vault = vault;
        quiet.setOnFinished(e -> apply());
        watcher = new VaultWatcher(vault.root(), path -> Platform.runLater(() -> seen(path)));
    }

    /** How many of the app's own git works are running (Baixar, Juntar versões, Voltar...). */
    private int held;

    /** A file changed on disk: taken in once the burst is over, or once the app's git work ends. */
    void seen(Path file) {
        pending.add(file.toAbsolutePath().normalize());
        if (held == 0) {
            quiet.playFromStart();
        }
    }

    /** The app's own git work begins: what it writes waits until it ends, so nothing half done is read. */
    void hold() {
        held++;
        quiet.stop();
    }

    /** The git work ended: what it changed, and the app did not read again itself, is taken in once. */
    void release() {
        held--;
        if (held == 0 && !pending.isEmpty()) {
            quiet.playFromStart();
        }
    }

    /** Takes in what changed since the last time. */
    void apply() {
        Set<Path> files = Set.copyOf(pending);
        pending.clear();
        // The data of the tracks (.properties): only what another program changed counts, and its
        // track is read again; the vault's own writes, seen here too, change nothing.
        Set<Track> tracks = new LinkedHashSet<>();
        boolean others = false;
        boolean newTracks = false;
        for (Path file : files) {
            var track = vault.trackOfProperties(file);
            if (track.isPresent()) {
                if (file.getFileName().toString().endsWith(".yaml") && vault.changedOutside(file)) {
                    tracks.add(track.get());
                }
            } else if (isTrackFile(file)) {
                // A track the vault does not have: brought by a pull, or fixed after a sync left it broken.
                newTracks |= vault.changedOutside(file);
            } else {
                others |= !inProperties(file);
            }
        }
        for (Track track : tracks) {
            main.reloadTrackFromDisk(track.id());
        }
        if (newTracks) {
            main.readNewTracksFromDisk();
        }
        if (others) {
            main.redrawAfterOutsideChange();
        }
        main.notes.changedOutside(files);
    }

    private static boolean isTrackFile(Path file) {
        Path folder = file.getParent();
        return file.getFileName().toString().equals(Vault.TRACK_FILE) && folder != null
                && folder.getFileName().toString().equals(Vault.PROPERTIES);
    }

    private static boolean inProperties(Path file) {
        for (Path part : file) {
            if (part.toString().equals(Vault.PROPERTIES)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void close() throws IOException {
        quiet.stop();
        watcher.close();
    }
}

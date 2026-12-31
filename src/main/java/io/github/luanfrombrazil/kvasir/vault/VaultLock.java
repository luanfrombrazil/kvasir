package io.github.luanfrombrazil.kvasir.vault;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Only one window per vault (D-63): the lock on .kvasir/lock while the vault is open, and the
 * file another start of the app leaves to ask the open one to show its window.
 */
final class VaultLock implements AutoCloseable {

    private final FileChannel channel;
    private final FileLock lock;

    private VaultLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    /** The lock of the vault whose app folder this is; refused when another window holds it. */
    static VaultLock take(Path root, Path app) throws IOException {
        FileChannel channel = FileChannel.open(app.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock;
        try {
            lock = channel.tryLock();
        } catch (OverlappingFileLockException e) {
            lock = null;
        }
        if (lock == null) {
            channel.close();
            throw new VaultInUseException(root);
        }
        return new VaultLock(channel, lock);
    }

    /** Asks the app that has this vault open to show its window; it deletes the file when it does. */
    static Path callOther(Path app) throws IOException {
        Path call = callFile(app);
        Files.createDirectories(call.getParent());
        Files.writeString(call, "");
        return call;
    }

    /** Whether another start asked for the window, taking the call away. */
    static boolean calledByOther(Path app) {
        try {
            return Files.deleteIfExists(callFile(app));
        } catch (IOException e) {
            return false;
        }
    }

    private static Path callFile(Path app) {
        return app.resolve("cache").resolve("show-window");
    }

    @Override
    public void close() throws IOException {
        lock.release();
        channel.close();
    }
}

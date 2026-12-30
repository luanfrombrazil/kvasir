package io.github.luanfrombrazil.kvasir.vault;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tells when files of the vault change outside the app, such as in Obsidian or after a git pull.
 * Calls back on its own thread. The app's own folder (.kvasir) and the git folders are ignored.
 */
public final class VaultWatcher implements AutoCloseable {

    private static final String APP_FOLDER = ".kvasir";

    private final WatchService service;
    private final Map<WatchKey, Path> folders = new HashMap<>();
    private final Consumer<Path> onChange;
    private final Thread thread;

    /** @param onChange receives each changed path, or the vault root when events were lost */
    public VaultWatcher(Path root, Consumer<Path> onChange) throws IOException {
        this.service = FileSystems.getDefault().newWatchService();
        this.onChange = onChange;
        registerTree(root);
        thread = Thread.ofPlatform().daemon().name("vault-watcher").start(() -> watch(root));
    }

    private void registerTree(Path start) throws IOException {
        Files.walkFileTree(start, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) throws IOException {
                if (folder.getFileName() != null && own(folder.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                WatchKey key = folder.register(service, StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
                synchronized (folders) {
                    folders.put(key, folder);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void watch(Path root) {
        try {
            while (true) {
                WatchKey key = service.take();
                Path folder;
                synchronized (folders) {
                    folder = folders.get(key);
                }
                for (WatchEvent<?> event : key.pollEvents()) {
                    if (event.kind() == StandardWatchEventKinds.OVERFLOW || folder == null) {
                        onChange.accept(root);
                        continue;
                    }
                    Path changed = folder.resolve((Path) event.context());
                    if (own(changed.getFileName().toString())) {
                        continue;
                    }
                    if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE && Files.isDirectory(changed)) {
                        registerQuietly(changed);
                    }
                    onChange.accept(changed);
                }
                if (!key.reset()) {
                    synchronized (folders) {
                        folders.remove(key);
                    }
                }
            }
        } catch (InterruptedException | ClosedWatchServiceException e) {
            // closing
        }
    }

    /**
     * What is never told: the vault's own folder, and the files the app writes beside another to
     * move them over it (a note being saved, .nota.tex.salvando; a .yaml, x.yaml.tmp). Each track's
     * .properties is watched: a change there from outside (a git pull) has its track read again,
     * and the app's own writes are told apart by their text (YamlFiles.changedOutside).
     */
    private static boolean own(String name) {
        return name.equals(APP_FOLDER) || name.equals(".git") || name.endsWith(".salvando") || name.endsWith(".tmp");
    }

    private void registerQuietly(Path folder) {
        try {
            registerTree(folder);
        } catch (IOException e) {
            // the folder vanished meanwhile
        }
    }

    @Override
    public void close() throws IOException {
        service.close();
        thread.interrupt();
    }
}

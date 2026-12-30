package io.github.luanfrombrazil.kvasir.vault;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * The system trash (D-34): the system's own where Java reaches it, as on Windows and macOS; on
 * Linux, where it often does not, the trash every desktop shares (the freedesktop.org Trash),
 * in the data folder of the user, with the record that lets the file manager put it back.
 */
public final class Trash {

    private static final DateTimeFormatter DELETION = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private Trash() {
    }

    /** Moves the file or folder to the trash. */
    public static void move(Path path) throws IOException {
        // The tests have a trash of their own, never the user's.
        String own = System.getProperty("kvasir.trash");
        if (own != null && !own.isBlank()) {
            move(path, Path.of(own));
            return;
        }
        if (desktop(path)) {
            return;
        }
        if (io.github.luanfrombrazil.kvasir.system.OperatingSystem.current() != io.github.luanfrombrazil.kvasir.system.OperatingSystem.LINUX) {
            throw new IOException("Could not move to the trash: " + path);
        }
        move(path, home());
    }

    private static boolean desktop(Path path) {
        try {
            return Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH)
                    && Desktop.getDesktop().moveToTrash(path.toFile());
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** The trash of the user: $XDG_DATA_HOME/Trash, or ~/.local/share/Trash. */
    static Path home() {
        String data = System.getenv("XDG_DATA_HOME");
        Path base = data == null || data.isBlank() ? Path.of(System.getProperty("user.home"), ".local", "share")
                : Path.of(data);
        return base.resolve("Trash");
    }

    /** Into the trash at that folder: the file under files/, and its record under info/. */
    static void move(Path path, Path trash) throws IOException {
        Path source = path.toAbsolutePath().normalize();
        Path files = Files.createDirectories(trash.resolve("files"));
        Path info = Files.createDirectories(trash.resolve("info"));
        String name = source.getFileName().toString();
        String record = "[Trash Info]\nPath=" + encode(source) + "\nDeletionDate=" + LocalDateTime.now().format(DELETION) + "\n";
        for (int n = 1; ; n++) {
            String taken = n == 1 ? name : stem(name) + "." + n + extension(name);
            Path recordFile = info.resolve(taken + ".trashinfo");
            try {
                // Made first and alone, so two deletions never take the same name.
                Files.writeString(recordFile, record, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            } catch (FileAlreadyExistsException used) {
                continue;
            }
            Path target = files.resolve(taken);
            if (Files.exists(target)) {
                // A file left there without its record: the record just made would claim it.
                Files.deleteIfExists(recordFile);
                continue;
            }
            try {
                moveAcross(source, target);
            } catch (IOException e) {
                Files.deleteIfExists(recordFile);
                throw e;
            }
            return;
        }
    }

    /** A plain move; on another disk, a copy and then the original goes. */
    private static void moveAcross(Path source, Path target) throws IOException {
        try {
            Files.move(source, target);
            return;
        } catch (DirectoryNotEmptyException otherDisk) {
            // a folder with files cannot simply move to another disk
        }
        try (Stream<Path> all = Files.walk(source)) {
            for (Path from : all.toList()) {
                Path to = target.resolve(source.relativize(from).toString());
                if (Files.isDirectory(from)) {
                    Files.createDirectories(to);
                } else {
                    Files.copy(from, to);
                }
            }
        }
        try (Stream<Path> all = Files.walk(source)) {
            for (Path gone : all.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(gone);
            }
        }
    }

    /** The path as the record writes it: each part percent-encoded, the slashes kept. */
    private static String encode(Path path) {
        String uri = path.toUri().toASCIIString().substring("file://".length());
        return uri.endsWith("/") && uri.length() > 1 ? uri.substring(0, uri.length() - 1) : uri;
    }

    private static String stem(String name) {
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? name : name.substring(0, dot);
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? "" : name.substring(dot);
    }
}

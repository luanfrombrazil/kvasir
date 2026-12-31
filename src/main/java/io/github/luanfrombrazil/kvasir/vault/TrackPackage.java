package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.system.OperatingSystem;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * A track out of the vault and back: the .zip of its folder, .properties included, or the clone
 * of a git repository whose root is such a folder. Both bring the same thing: the notes, the
 * cards, the states and types, the dates, the tasks and the decks. The files of the Biblioteca
 * stay out, and show as missing where the track used them.
 */
public final class TrackPackage {

    public static final String EXTENSION = ".zip";
    private static final long CLONE_SECONDS = 300;

    private TrackPackage() {
    }

    /**
     * The track's folder in a .zip, under a folder of its name; git's own folder stays out, and so
     * does the .zip itself when it is saved inside the track.
     */
    public static void export(Path trackFolder, Path zip) throws IOException {
        String top = trackFolder.getFileName().toString();
        Path temporary = zip.resolveSibling(zip.getFileName() + ".tmp");
        Path ownZip = zip.toAbsolutePath().normalize();
        Path ownTemporary = temporary.toAbsolutePath().normalize();
        try (OutputStream out = Files.newOutputStream(temporary); ZipOutputStream entries = new ZipOutputStream(out);
             Stream<Path> files = Files.walk(trackFolder)) {
            for (Path file : files.sorted().toList()) {
                String inside = trackFolder.relativize(file).toString().replace('\\', '/');
                if (inside.equals(".git") || inside.startsWith(".git/")) {
                    continue;
                }
                Path absolute = file.toAbsolutePath().normalize();
                if (absolute.equals(ownZip) || absolute.equals(ownTemporary)) {
                    continue;
                }
                String name = top + (inside.isEmpty() ? "" : "/" + inside);
                if (Files.isDirectory(file)) {
                    entries.putNextEntry(new ZipEntry(name + "/"));
                } else {
                    entries.putNextEntry(new ZipEntry(name));
                    Files.copy(file, entries);
                }
                entries.closeEntry();
            }
        } catch (IOException e) {
            Files.deleteIfExists(temporary);
            throw e;
        }
        Files.move(temporary, zip, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Takes the .zip out into a new folder in temporary and gives the track's folder in it: the
     * one with .properties, at the top or one level down.
     */
    public static Path unzip(Path zip, Path temporary) throws IOException {
        Path into = Files.createTempDirectory(temporary, "trilha-");
        try {
            try (InputStream in = Files.newInputStream(zip); ZipInputStream entries = new ZipInputStream(in)) {
                for (ZipEntry entry; (entry = entries.getNextEntry()) != null; ) {
                    Path target = into.resolve(entry.getName()).normalize();
                    // A name with .. would write outside the folder.
                    if (!target.startsWith(into)) {
                        throw new IOException("Arquivo inválido no .zip: " + entry.getName());
                    }
                    if (entry.isDirectory()) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(entries, target);
                    }
                }
            }
            return trackFolder(into);
        } catch (IOException | RuntimeException failed) {
            // What came out of a .zip that is no track goes away with the error.
            deleteQuietly(into);
            throw failed;
        }
    }

    /** Clones the repository into a new folder in temporary and gives the track's folder in it. */
    public static Path cloneRepository(String url, Path temporary) throws IOException, InterruptedException {
        String link = url.strip();
        if (link.isEmpty() || link.startsWith("-")) {
            throw new IOException("Link de repositório inválido");
        }
        Path into = Files.createTempDirectory(temporary, "trilha-");
        try {
            return cloneInto(link, into);
        } catch (IOException | InterruptedException | RuntimeException failed) {
            // A clone that failed or is no track goes away with the error.
            deleteQuietly(into);
            throw failed;
        }
    }

    private static Path cloneInto(String link, Path into) throws IOException, InterruptedException {
        Path clone = into.resolve("repositorio");
        List<String> command = new ArrayList<>(List.of(OperatingSystem.current().executable("git"),
                "clone", "--depth", "1", "--", link, clone.toString()));
        Process process;
        try {
            ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
            // A private repository asks for a password on the terminal, which the app does not have.
            builder.environment().put("GIT_TERMINAL_PROMPT", "0");
            process = builder.start();
        } catch (IOException noGit) {
            throw new IOException("O git não foi encontrado");
        }
        process.getOutputStream().close();
        // Read aside, so the wait below can give up: reading here would wait for git to end.
        java.util.concurrent.CompletableFuture<byte[]> said = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                return process.getInputStream().readAllBytes();
            } catch (IOException e) {
                return new byte[0];
            }
        });
        if (!process.waitFor(CLONE_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("O git demorou demais");
        }
        if (process.exitValue() != 0) {
            String text = new String(said.join(), java.nio.charset.StandardCharsets.UTF_8).strip();
            String last = text.lines().reduce((a, b) -> b).orElse("");
            throw new IOException("O git não clonou: " + last);
        }
        return trackFolder(into);
    }

    /**
     * The folder unzip or cloneRepository made for this track folder: its ancestor right inside
     * temporary whose name starts with trilha-; null when there is none, so nothing else is deleted.
     */
    public static Path madeFolder(Path trackFolder, Path temporary) {
        Path base = temporary.toAbsolutePath().normalize();
        for (Path at = trackFolder.toAbsolutePath().normalize(); at != null; at = at.getParent()) {
            Path parent = at.getParent();
            if (parent != null && parent.equals(base)) {
                return at.getFileName().toString().startsWith("trilha-") ? at : null;
            }
        }
        return null;
    }

    /** The folder with .properties/track.yaml: the given one, or the only one inside it with it. */
    static Path trackFolder(Path folder) throws IOException {
        if (Vault.trackId(folder) != null) {
            return folder;
        }
        try (Stream<Path> inside = Files.list(folder)) {
            List<Path> found = inside.filter(Files::isDirectory).filter(f -> Vault.trackId(f) != null).toList();
            if (found.size() == 1) {
                return found.getFirst();
            }
        }
        throw new IOException("Não é uma trilha do Kvasir");
    }

    /** Deletes a folder made by unzip or cloneRepository, after the track left it. */
    public static void deleteQuietly(Path folder) {
        if (folder == null || !Files.exists(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                file.toFile().setWritable(true);
                Files.deleteIfExists(file);
            }
        } catch (IOException | java.io.UncheckedIOException ignored) {
            // a temporary folder: the system clears it
        }
    }
}

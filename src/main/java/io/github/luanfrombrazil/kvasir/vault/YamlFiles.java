package io.github.luanfrombrazil.kvasir.vault;

import org.snakeyaml.engine.v2.api.Dump;
import org.snakeyaml.engine.v2.api.DumpSettings;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.common.FlowStyle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/** Reads and writes the small YAML files of the vault. A crash while writing never corrupts a file. */
public final class YamlFiles {

    private YamlFiles() {
    }

    public static void write(Path file, Map<String, Object> data) throws IOException {
        Files.createDirectories(file.getParent());
        DumpSettings settings = DumpSettings.builder().setDefaultFlowStyle(FlowStyle.BLOCK).build();
        String yaml = new Dump(settings).dumpToString(data);
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, yaml, StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        KNOWN.put(key(file), yaml);
    }

    /**
     * Each file as the app last read or wrote it: a change seen on disk with the same text is the
     * app's own, and only one with another text came from outside (a git pull, a sync).
     */
    private static final Map<Path, String> KNOWN = new java.util.concurrent.ConcurrentHashMap<>();

    private static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    /** Deletes the file, as the app's own change: not taken as one from outside. */
    public static void delete(Path file) throws IOException {
        KNOWN.remove(key(file));
        Files.deleteIfExists(file);
    }

    /**
     * Whether the file is not as the app last read or wrote it: changed, created or deleted outside.
     * A file the app never knew and that is not there has not changed.
     */
    public static boolean changedOutside(Path file) {
        String known = KNOWN.get(key(file));
        if (!Files.isRegularFile(file)) {
            return known != null;
        }
        try {
            return !Files.readString(file, StandardCharsets.UTF_8).equals(known);
        } catch (IOException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> read(Path file) throws IOException {
        Load load = new Load(LoadSettings.builder().build());
        Object data;
        String text = Files.readString(file, StandardCharsets.UTF_8);
        KNOWN.put(key(file), text);
        try {
            data = load.loadFromString(text);
        } catch (RuntimeException e) {
            // A typo, conflict marks of a git done outside: the file is named, the app does not close.
            throw new IOException("O arquivo " + file.getFileName() + " tem um erro: " + firstLine(e.getMessage()), e);
        }
        if (data == null) {
            return new java.util.LinkedHashMap<>();
        }
        if (!(data instanceof Map<?, ?>)) {
            throw new IOException("O arquivo " + file.getFileName() + " não tem o formato esperado");
        }
        return (Map<String, Object>) data;
    }

    private static String firstLine(String message) {
        return message == null ? "" : message.lines().findFirst().orElse("");
    }
}

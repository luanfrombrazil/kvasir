package io.github.luanfrombrazil.kvasir.vault;

import org.snakeyaml.engine.v2.api.Dump;
import org.snakeyaml.engine.v2.api.DumpSettings;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.common.FlowStyle;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads and writes the small YAML files of the vault. A crash while writing never corrupts a file. */
public final class YamlFiles {

    private YamlFiles() {
    }

    /** Writes the data and gives back the text written, for whoever keeps track of its own writes. */
    public static String write(Path file, Map<String, Object> data) throws IOException {
        Files.createDirectories(file.getParent());
        DumpSettings settings = DumpSettings.builder().setDefaultFlowStyle(FlowStyle.BLOCK).build();
        String yaml = new Dump(settings).dumpToString(data);
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, yaml, StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        return yaml;
    }

    public static Map<String, Object> read(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8), file);
    }

    /** The data of a file's text, already read; the file only names it in an error. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parse(String text, Path file) throws IOException {
        Load load = new Load(LoadSettings.builder().build());
        Object data;
        try {
            data = load.loadFromString(text);
        } catch (YamlEngineException e) {
            // A typo, conflict marks of a git done outside: the file is named, the app does not close.
            throw new IOException("O arquivo " + file.getFileName() + " tem um erro: " + firstLine(e.getMessage()), e);
        }
        if (data == null) {
            return new LinkedHashMap<>();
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

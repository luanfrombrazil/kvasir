package io.github.luanfrombrazil.kvasir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The report of a pente fino test: written under target/ to be read, and failing on each line marked PROBLEMA. */
public final class Reports {

    public static final String PROBLEM = "PROBLEMA";

    private Reports() {
    }

    public static void write(String name, List<String> lines) throws IOException {
        Path file = Path.of("target", name);
        Files.createDirectories(file.getParent());
        Files.write(file, lines);
        List<String> problems = lines.stream().filter(line -> line.startsWith(PROBLEM)).toList();
        if (!problems.isEmpty()) {
            throw new AssertionError(problems.size() + " problema(s), veja " + file + ":\n" + String.join("\n", problems));
        }
    }
}

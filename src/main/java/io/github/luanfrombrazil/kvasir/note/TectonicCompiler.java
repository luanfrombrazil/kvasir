package io.github.luanfrombrazil.kvasir.note;

import io.github.luanfrombrazil.kvasir.system.OperatingSystem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compiles a note: with the Tectonic that comes with the app, or with the TeX installed on the
 * machine (latexmk, or else pdflatex), as chosen in Configurações › Editor. Never call it from the
 * JavaFX thread.
 */
public final class TectonicCompiler {

    /** @param line 1-based, or 0 when the log does not say */
    public record Problem(int line, String message) {
    }

    /** @param pdf the produced file; null when the compilation failed */
    public record Result(Path pdf, List<Problem> problems, String log) {
        public boolean succeeded() {
            return pdf != null;
        }
    }

    private static final Pattern TEX_ERROR = Pattern.compile("^! (.*)$");
    private static final Pattern TEX_LINE = Pattern.compile("^l\\.(\\d+) .*$");
    private static final Pattern GENERAL_ERROR = Pattern.compile("^error: (.*)$");
    /** Tectonic's own way: "error: nota.tex:5: Undefined control sequence". */
    private static final Pattern PLACED_ERROR = Pattern.compile("^error: (?:[A-Za-z]:)?[^:]+:(\\d+): (.*)$");
    private static final long TIMEOUT_SECONDS = 600;
    private static final String PROPERTY = "kvasir.tectonic";
    private static final String EXECUTABLE = OperatingSystem.current().executable("tectonic");
    private static final Path TOOL_PATH = Path.of("tools", "tectonic", EXECUTABLE);

    /** Who compiles the notes. */
    public enum Engine {
        /** The Tectonic that comes with the app; it fetches the packages it needs. */
        TECTONIC,
        /** The TeX installed on the machine, such as MiKTeX or TeX Live. */
        SYSTEM;

        /** The engine kept in the settings; Tectonic when there is none. */
        public static Engine of(Object saved) {
            for (Engine engine : values()) {
                if (engine.name().equals(saved)) {
                    return engine;
                }
            }
            return TECTONIC;
        }
    }

    private static volatile Engine engine = Engine.TECTONIC;

    private final Path executable;
    private final Engine kind;

    public TectonicCompiler(Path executable) {
        this(executable, Engine.TECTONIC);
    }

    public TectonicCompiler(Path executable, Engine kind) {
        this.executable = executable;
        this.kind = kind;
    }

    public static Engine engine() {
        return engine;
    }

    public static void setEngine(Engine chosen) {
        engine = chosen == null ? Engine.TECTONIC : chosen;
    }

    /** The compiler of the engine chosen, if it is on this machine. */
    public static Optional<TectonicCompiler> find() {
        return engine == Engine.SYSTEM ? findSystem() : findTectonic();
    }

    /** latexmk, or else pdflatex, in the system PATH. */
    public static Optional<TectonicCompiler> findSystem() {
        String systemPath = System.getenv("PATH");
        if (systemPath == null) {
            return Optional.empty();
        }
        for (String program : List.of("latexmk", "pdflatex")) {
            for (String folder : systemPath.split(java.io.File.pathSeparator)) {
                if (folder.isBlank()) {
                    continue;
                }
                try {
                    Path candidate = Path.of(folder.strip()).resolve(OperatingSystem.current().executable(program));
                    if (Files.isRegularFile(candidate)) {
                        return Optional.of(new TectonicCompiler(candidate.toAbsolutePath(), Engine.SYSTEM));
                    }
                } catch (java.nio.file.InvalidPathException ignored) {
                    // a folder of the PATH that is not a path
                }
            }
        }
        return Optional.empty();
    }

    /** Where the program is. */
    public Path executable() {
        return executable;
    }

    /**
     * Looks, in order: in the system property; in tools/tectonic of the working folder and of
     * every folder above where the program's classes are, which works from Maven, from an IDE
     * and next to an installed program; and finally in the system PATH.
     */
    public static Optional<TectonicCompiler> findTectonic() {
        return candidates().stream()
                .filter(Files::isRegularFile)
                .findFirst()
                .map(path -> new TectonicCompiler(path.toAbsolutePath()));
    }

    /** Every place searched, in order, for the error message. */
    public static List<Path> candidates() {
        List<Path> places = new ArrayList<>();
        String configured = System.getProperty(PROPERTY);
        if (configured != null) {
            places.add(Path.of(configured));
        }
        places.add(Path.of("").toAbsolutePath().resolve(TOOL_PATH));
        try {
            Path code = Path.of(TectonicCompiler.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            for (Path folder = code; folder != null; folder = folder.getParent()) {
                places.add(folder.resolve(TOOL_PATH));
            }
        } catch (Exception e) {
            // no code location: the other places still count
        }
        String systemPath = System.getenv("PATH");
        if (systemPath != null) {
            for (String folder : systemPath.split(java.io.File.pathSeparator)) {
                if (!folder.isBlank()) {
                    places.add(Path.of(folder).resolve(EXECUTABLE));
                }
            }
        }
        return places.stream().distinct().toList();
    }

    public Result compile(Path texFile, Path outputFolder) throws IOException, InterruptedException {
        return compile(texFile, Files.readString(texFile, StandardCharsets.UTF_8), outputFolder);
    }

    /**
     * Compiles this text as if it were the note's file. Works on a private copy, because the
     * note may be saved again while the compiler is reading; images and inputs are still
     * found next to the note.
     */
    public Result compile(Path texFile, String content, Path outputFolder) throws IOException, InterruptedException {
        Files.createDirectories(outputFolder);
        String fileName = texFile.getFileName().toString();
        Path copy = outputFolder.resolve(fileName);
        Files.writeString(copy, TexTable.blankPlaceholders(content), StandardCharsets.UTF_8);
        // The pictures of the note live in the card's folder, named like the note.
        String stem = fileName.endsWith(".tex") ? fileName.substring(0, fileName.length() - 4) : fileName;
        Path folder = texFile.toAbsolutePath().getParent().resolve(stem);
        List<Path> searched = new ArrayList<>(List.of(texFile.toAbsolutePath().getParent()));
        if (Files.isDirectory(folder)) {
            searched.add(folder);
        }
        ProcessBuilder builder = new ProcessBuilder(command(fileName, searched))
                .directory(outputFolder.toAbsolutePath().toFile())
                .redirectErrorStream(true);
        if (kind == Engine.SYSTEM) {
            // TeX finds the inputs and the bibliography in the folders of the list, then in its own.
            String folders = String.join(java.io.File.pathSeparator, searched.stream().map(Path::toString).toList())
                    + java.io.File.pathSeparator;
            builder.environment().put("TEXINPUTS", folders);
            builder.environment().put("BIBINPUTS", folders);
        }
        Process process = builder.start();
        StringBuilder log = new StringBuilder();
        Thread reader = Thread.ofVirtual().start(() -> {
            try {
                log.append(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                log.append(e.getMessage());
            }
        });
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return new Result(null, List.of(new Problem(0, "A compilação demorou demais.")), log.toString());
        }
        reader.join();
        String output = log.toString();
        String name = texFile.getFileName().toString().replaceFirst("\\.tex$", "") + ".pdf";
        Path pdf = outputFolder.resolve(name);
        if (process.exitValue() != 0 || !Files.exists(pdf)) {
            return new Result(null, parseProblems(output), output);
        }
        // The next compilation may fail with another text; this one is the paper's.
        Files.writeString(textOf(pdf), content, StandardCharsets.UTF_8);
        return new Result(pdf, List.of(), output);
    }

    /** The command line of the engine, run in the output folder. */
    List<String> command(String fileName, List<Path> searched) {
        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        if (kind == Engine.TECTONIC) {
            command.addAll(List.of("-X", "compile", fileName, "--synctex", "--outdir", "."));
            for (Path folder : searched) {
                command.add("-Z");
                command.add("search-path=" + folder);
            }
        } else if (executable.getFileName().toString().startsWith("latexmk")) {
            command.addAll(List.of("-pdf", "-interaction=nonstopmode", "-synctex=1", "-outdir=.", fileName));
        } else {
            command.addAll(List.of("-interaction=nonstopmode", "-synctex=1", fileName));
        }
        return command;
    }

    /** The text a PDF came from, kept beside it: the lines SyncTeX names are of this text. */
    public static Path textOf(Path pdf) {
        return pdf.resolveSibling(pdf.getFileName().toString().replaceFirst("\\.pdf$", "") + ".compiled");
    }

    /** The errors in Tectonic's output: TeX ones with their line first, then the general ones. */
    static List<Problem> parseProblems(String log) {
        List<Problem> withLine = new ArrayList<>();
        List<Problem> general = new ArrayList<>();
        String pending = null;
        for (String line : log.split("\\R")) {
            Matcher tex = TEX_ERROR.matcher(line);
            Matcher position = TEX_LINE.matcher(line);
            Matcher placed = PLACED_ERROR.matcher(line);
            Matcher other = GENERAL_ERROR.matcher(line);
            if (tex.matches()) {
                if (pending != null) {
                    general.add(new Problem(0, explained(pending)));
                }
                pending = tex.group(1);
            } else if (position.matches() && pending != null) {
                addOnce(withLine, new Problem(Integer.parseInt(position.group(1)), pending));
                pending = null;
            } else if (placed.matches()) {
                addOnce(withLine, new Problem(Integer.parseInt(placed.group(1)), placed.group(2)));
            } else if (other.matches()) {
                general.add(new Problem(0, other.group(1)));
            }
        }
        // An error TeX gives no line for, such as the end of the file reached inside braces: not lost.
        if (pending != null) {
            general.addFirst(new Problem(0, explained(pending)));
        }
        withLine.addAll(general);
        return withLine;
    }

    /** The same error, told by TeX and again by Tectonic, is listed once. */
    private static void addOnce(List<Problem> problems, Problem problem) {
        String message = problem.message().replaceFirst("\\.$", "");
        if (problems.stream().noneMatch(p -> p.line() == problem.line() && p.message().replaceFirst("\\.$", "").equals(message))) {
            problems.add(problem);
        }
    }

    /** What some errors without a line mean, said with them. */
    private static String explained(String error) {
        if (error.startsWith("File ended while scanning") || error.startsWith("Emergency stop")) {
            return error + " (uma chave { ou um ambiente \\begin ficou sem fechar)";
        }
        return error;
    }
}

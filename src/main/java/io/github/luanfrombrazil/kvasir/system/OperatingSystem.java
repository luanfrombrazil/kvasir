package io.github.luanfrombrazil.kvasir.system;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * The system the app runs on, and what changes with it: where the person's config lives, the name
 * of a program, and how a file, a folder or a link is opened. Everything that differs between
 * Windows, Mac and Linux asks here, so each place does not guess on its own.
 */
public enum OperatingSystem {
    WINDOWS, MAC, LINUX;

    private static final OperatingSystem CURRENT = of(System.getProperty("os.name", ""));

    /** The system this app runs on. */
    public static OperatingSystem current() {
        return CURRENT;
    }

    /** The system named so by os.name; Linux for anything that is neither Windows nor Mac. */
    public static OperatingSystem of(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("windows")) {
            return WINDOWS;
        }
        if (lower.startsWith("mac") || lower.startsWith("darwin")) {
            return MAC;
        }
        return LINUX;
    }

    public boolean isWindows() {
        return this == WINDOWS;
    }

    /** The file name of a program: tectonic.exe on Windows, tectonic elsewhere. */
    public String executable(String program) {
        return this == WINDOWS ? program + ".exe" : program;
    }

    /**
     * The folder of the app's own config for the person: %APPDATA%\Kvasir on Windows,
     * ~/Library/Application Support/Kvasir on Mac, and $XDG_CONFIG_HOME/Kvasir (~/.config/Kvasir)
     * on Linux. The folder of the old name (SecondBrain, or ~/.secondbrain from before that) is
     * renamed to it the first time; if it cannot be, it is used as it is.
     */
    public Path configFolder(Function<String, String> env, Path home) {
        Path base = switch (this) {
            case WINDOWS -> {
                String appData = env.apply("APPDATA");
                yield appData != null && !appData.isBlank() ? Path.of(appData) : null;
            }
            case MAC -> home.resolve("Library").resolve("Application Support");
            case LINUX -> {
                String config = env.apply("XDG_CONFIG_HOME");
                yield config != null && !config.isBlank() ? Path.of(config) : home.resolve(".config");
            }
        };
        Path folder = base == null ? home.resolve(".kvasir") : base.resolve("Kvasir");
        if (Files.exists(folder)) {
            return folder;
        }
        List<Path> old = new java.util.ArrayList<>();
        if (base != null) {
            old.add(base.resolve("SecondBrain"));
        }
        old.add(home.resolve(".secondbrain"));
        for (Path before : old) {
            if (Files.isDirectory(before)) {
                try {
                    Files.createDirectories(folder.getParent());
                    Files.move(before, folder);
                    return folder;
                } catch (java.io.IOException e) {
                    return before;
                }
            }
        }
        return folder;
    }

    /** The config folder of the person running the app. */
    public Path configFolder() {
        return configFolder(System::getenv, Path.of(System.getProperty("user.home")));
    }

    /**
     * The commands that show a file selected in the system's file manager, the first that works
     * wins: Explorer on Windows, Finder on Mac, and on Linux the file manager over D-Bus, or else
     * its folder opened.
     */
    public List<List<String>> showInFolderCommands(Path file) {
        String path = file.toAbsolutePath().toString();
        Path folder = Files.isDirectory(file) ? file : file.toAbsolutePath().getParent();
        return switch (this) {
            case WINDOWS -> List.of(List.of("explorer.exe", "/select,", path));
            case MAC -> List.of(List.of("open", "-R", path));
            case LINUX -> List.of(
                    List.of("dbus-send", "--session", "--print-reply", "--dest=org.freedesktop.FileManager1",
                            "--type=method_call", "/org/freedesktop/FileManager1",
                            "org.freedesktop.FileManager1.ShowItems",
                            "array:string:" + file.toAbsolutePath().toUri(), "string:"),
                    List.of("xdg-open", folder.toString()));
        };
    }

    /** The command that opens a file or a link with the program the system gives it. */
    public List<String> openCommand(String target) {
        return switch (this) {
            case WINDOWS -> List.of("rundll32", "url.dll,FileProtocolHandler", target);
            case MAC -> List.of("open", target);
            case LINUX -> List.of("xdg-open", target);
        };
    }

    /** Shows the file selected in the file manager, or at least its folder. */
    public void showInFolder(Path file) throws IOException {
        IOException last = null;
        for (List<String> command : showInFolderCommands(file)) {
            try {
                if (run(command, this != WINDOWS)) {
                    return;
                }
            } catch (IOException e) {
                last = e;
            }
        }
        try {
            desktop().open((Files.isDirectory(file) ? file : file.toAbsolutePath().getParent()).toFile());
        } catch (IOException | RuntimeException e) {
            throw last != null ? last : new IOException(e.getMessage(), e);
        }
    }

    /** Opens the file with the program the system gives it. */
    public void open(Path file) throws IOException {
        if (this == WINDOWS && desktopWorks()) {
            desktop().open(file.toFile());
            return;
        }
        if (!run(openCommand(file.toAbsolutePath().toString()), false)) {
            desktop().open(file.toFile());
        }
    }

    /** Opens the link in the browser. */
    public void browse(String url) throws IOException {
        if (this == WINDOWS && desktopWorks()) {
            desktop().browse(URI.create(url));
            return;
        }
        if (!run(openCommand(url), false)) {
            desktop().browse(URI.create(url));
        }
    }

    /**
     * Runs the command. When wait is true it is good only if it ends with 0 within a few
     * seconds; otherwise starting it is enough. False when the program is not there.
     */
    private static boolean run(List<String> command, boolean wait) throws IOException {
        Process process;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            return false;
        }
        if (!wait) {
            return true;
        }
        try {
            return process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }

    private static boolean desktopWorks() {
        return java.awt.Desktop.isDesktopSupported();
    }

    private static java.awt.Desktop desktop() throws IOException {
        if (!desktopWorks()) {
            throw new IOException("Nenhum programa para abrir");
        }
        return java.awt.Desktop.getDesktop();
    }

    /** For tests: the env of a map. */
    public static Function<String, String> env(Map<String, String> values) {
        return values::get;
    }
}

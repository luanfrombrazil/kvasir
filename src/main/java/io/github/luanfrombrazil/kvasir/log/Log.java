package io.github.luanfrombrazil.kvasir.log;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * The trace of what went wrong, so a failure on the person's computer can be found later. Until
 * {@link #toFile} is called it goes only to the console, as in the tests. Depends on nothing.
 */
public final class Log {

    private static final Logger LOGGER = Logger.getLogger("io.github.luanfrombrazil.kvasir");
    private static final String FILE = "kvasir.log";
    /** Two files of one megabyte at most: the newest is kvasir.log.0, the one before kvasir.log.1. */
    private static final int LIMIT = 1_000_000;
    private static final int FILES = 2;

    private static FileHandler file;

    private Log() {
    }

    /**
     * From now on the log is also written in kvasir.log.0 in this folder, and an error no one
     * caught goes there too.
     */
    public static synchronized void toFile(Path folder) {
        if (file != null) {
            return;
        }
        try {
            Files.createDirectories(folder);
            file = new FileHandler(folder.resolve(FILE).toString().replace("%", "%%"), LIMIT, FILES, true);
            file.setFormatter(new SimpleFormatter());
            file.setEncoding("UTF-8");
            LOGGER.addHandler(file);
        } catch (IOException | RuntimeException e) {
            LOGGER.log(Level.WARNING, "No log file in " + folder, e);
        }
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            error("Uncaught in " + thread.getName(), error);
            if (before != null) {
                before.uncaughtException(thread, error);
            }
        });
    }

    /** Something failed and the app went on: what it was, and why. */
    public static void error(String what, Throwable why) {
        LOGGER.log(Level.WARNING, what, why);
    }

    /** Something worth knowing later that is not an exception. */
    public static void warn(String what) {
        LOGGER.warning(what);
    }

    /** Something that happened, for the trace. */
    public static void info(String what) {
        LOGGER.info(what);
    }
}

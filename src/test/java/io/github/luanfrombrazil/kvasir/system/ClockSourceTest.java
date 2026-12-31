package io.github.luanfrombrazil.kvasir.system;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The app has one time zone, the calendar's (R-8): the day, the time of day and the zone of new
 * dates all come from CalendarSettings, so the Início, the Foco, the flashcards and the
 * calendar agree. Only the places that are about the system itself read its clock.
 */
class ClockSourceTest {

    private static final Path SOURCES = Path.of("src/main/java/io/github/luanfrombrazil/kvasir");

    /** The system's day, time of day or zone, read without the app's zone. */
    private static final Pattern SYSTEM_CLOCK = Pattern.compile(
            "\\b(LocalDate|LocalDateTime|LocalTime|ZonedDateTime|OffsetDateTime)\\.now\\(\\)"
                    + "|ZoneId\\.systemDefault\\(\\)|TimeZone\\.getDefault\\(\\)|Clock\\.systemDefaultZone\\(\\)");

    /** The files that are about the system itself, and why. */
    private static final Map<String, String> SYSTEM = Map.of(
            "calendar/CalendarSettings.java", "the app's zone is the system's when none is chosen",
            "app/SettingsController.java", "names the system's zone in the choice \"Do sistema\"",
            "vault/Trash.java", "the trash of the desktop records the system's local time",
            "graph/lab/Samples.java", "sample cards of the graph lab, outside the app");

    @Test
    void onlyTheCalendarSettingsReadTheSystemsClock() throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
                String name = SOURCES.relativize(file).toString().replace('\\', '/');
                if (SYSTEM.containsKey(name)) {
                    continue;
                }
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    if (SYSTEM_CLOCK.matcher(lines.get(i)).find()) {
                        found.add(name + ":" + (i + 1) + "  " + lines.get(i).strip());
                    }
                }
            }
        }
        assertEquals(List.of(), found, "the system's clock instead of CalendarSettings");
    }
}

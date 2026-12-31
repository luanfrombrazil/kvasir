package io.github.luanfrombrazil.kvasir.project;

import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A repository is fetched once a day of the app's calendar (R-7): its data is marked with the
 * day it is compared with, even when the app's time zone is on another day than the system's.
 */
class RepositoryFetchDayTest {

    @Test
    void theDataIsMarkedWithTheAppsDayAndFetchedOnceThatDay() throws Exception {
        // One of the two is always on another day than the system.
        ZoneId app = Stream.of("Etc/GMT+12", "Pacific/Kiritimati").map(ZoneId::of)
                .filter(zone -> !LocalDate.now(zone).equals(LocalDate.now())).findFirst().orElseThrow();
        LocalDate today = LocalDate.now(app);
        RepositorySource github = (url, day) -> GitHub.fromApi(url,
                "{\"name\": \"kvasir\", \"owner\": {\"login\": \"luan\"}}", null, null, 0, null, day);
        RepositoryFetcher fetcher = new RepositoryFetcher(github, Runnable::run);

        RepositoryProperty.Repository learned = fetcher.complete("https://github.com/luan/kvasir", today)
                .get().orElseThrow();
        assertEquals(today.toString(), learned.fetched(), "marked with the system's day");
        assertFalse(RepositoryFetcher.due(learned, today), "fetched again on the same day");
        assertTrue(RepositoryFetcher.due(learned, today.plusDays(1)));
    }
}

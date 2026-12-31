package io.github.luanfrombrazil.kvasir.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The user's config with an error is kept aside before it is written over: each different one (R-20). */
class UserConfigTest {

    @TempDir
    Path folder;

    @AfterEach
    void forget() {
        System.clearProperty(UserConfig.FOLDER_PROPERTY);
    }

    @Test
    void twoBreaksKeepTwoCopiesAndAReadingAgainKeepsNoMore() throws Exception {
        System.setProperty(UserConfig.FOLDER_PROPERTY, folder.toString());
        Path file = UserConfig.file();
        Files.writeString(file, "githubToken: [primeira\n");
        UserConfig.githubToken();
        UserConfig.githubToken();
        Files.writeString(file, "githubToken: [segunda\n");
        UserConfig.githubToken();
        List<String> kept;
        try (Stream<Path> files = Files.list(folder)) {
            kept = files.filter(f -> f.getFileName().toString().contains(".com-erro")).sorted()
                    .map(f -> {
                        try {
                            return Files.readString(f).strip();
                        } catch (java.io.IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    }).toList();
        }
        assertEquals(List.of("githubToken: [primeira", "githubToken: [segunda"), kept);
    }
}

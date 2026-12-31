package io.github.luanfrombrazil.kvasir.update;

import com.sun.net.httpserver.HttpServer;
import io.github.luanfrombrazil.kvasir.github.GitHubApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Atualizar downloads the file of the Release; a failed download leaves nothing behind. */
class AppUpdateTest {

    private static final byte[] SETUP = "the new installer".getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path folder;

    private HttpServer server;

    @BeforeEach
    void serve() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/Kvasir-0.2.exe", exchange -> {
            exchange.sendResponseHeaders(200, SETUP.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(SETUP);
            }
        });
        server.createContext("/missing.exe", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String url(String file) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/" + file;
    }

    private AppUpdate update() {
        return new AppUpdate(Version.of("0.1").orElseThrow(), new Installation.WindowsSetup(folder),
                new Releases(new GitHubApi(() -> null)));
    }

    @Test
    void downloadsTheFileAndGivesTheCommandThatInstallsIt() throws IOException {
        Release release = new Release(Version.of("v0.2").orElseThrow(), "Kvasir-0.2.exe", url("Kvasir-0.2.exe"));
        List<String> command = update().download(release);
        assertEquals(List.of(folder.resolve("Kvasir-0.2.exe").toString()), command);
        assertArrayEquals(SETUP, Files.readAllBytes(folder.resolve("Kvasir-0.2.exe")));
    }

    @Test
    void aFailedDownloadLeavesNoFile() {
        Release release = new Release(Version.of("v0.2").orElseThrow(), "missing.exe", url("missing.exe"));
        assertThrows(IOException.class, () -> update().download(release));
        assertFalse(Files.exists(folder.resolve("missing.exe")));
    }
}

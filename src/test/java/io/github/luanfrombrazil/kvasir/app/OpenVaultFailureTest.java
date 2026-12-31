package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.config.UserConfig;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An opening that fails on a broken file of the vault, with the MCP server on: nothing keeps
 * running, so the port is free for the next opening. No window opens.
 */
class OpenVaultFailureTest {

    @TempDir
    Path root;
    @TempDir
    Path user;

    private String before;

    @BeforeEach
    void ownConfiguration() {
        before = System.getProperty(UserConfig.FOLDER_PROPERTY);
        System.setProperty(UserConfig.FOLDER_PROPERTY, user.toString());
    }

    @AfterEach
    void back() {
        if (before == null) {
            System.clearProperty(UserConfig.FOLDER_PROPERTY);
        } else {
            System.setProperty(UserConfig.FOLDER_PROPERTY, before);
        }
    }

    @Test
    void aFailedOpeningLeavesThePortFree() throws Exception {
        int port;
        try (ServerSocket free = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            port = free.getLocalPort();
        }
        UserConfig.setMcpOn(true);
        UserConfig.setMcpPort(port);
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Cálculo");
            // Read late in the opening, after the server used to start.
            Files.writeString(root.resolve(".kvasir").resolve("reading.yaml"), "livro: [quebrado\n");
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            CompletableFuture<Boolean> failed = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    new MainView(vault);
                    failed.complete(false);
                } catch (IOException | RuntimeException e) {
                    failed.complete(true);
                }
            });
            assertTrue(failed.get(30, TimeUnit.SECONDS), "the broken file did not stop the opening");
        }
        try (ServerSocket again = new ServerSocket(port, 0, InetAddress.getLoopbackAddress())) {
            assertTrue(again.isBound());
        } catch (IOException inUse) {
            throw new AssertionError("the MCP server of the failed opening still holds the port", inUse);
        }
    }
}

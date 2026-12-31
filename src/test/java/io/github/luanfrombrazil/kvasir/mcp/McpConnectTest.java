package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.json.Json;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Conectar writes into the clients' files, keeping what was there, only in temporary folders here. */
class McpConnectTest {

    @TempDir
    Path home;

    @Test
    @SuppressWarnings("unchecked")
    void claudeCodeGetsTheAddressAndKeepsTheRest() throws Exception {
        Path file = McpConnect.claudeCodeFile(home);
        Files.writeString(file, "{\"numStartups\": 12, \"tipsHistory\": {\"x\": 1.50}, \"big\": 123456789012345678901234,"
                + " \"mcpServers\": {\"outro\": {\"command\": \"x\"}}}");
        assertFalse(McpConnect.connected(file));
        McpConnect.connectClaudeCode(file, "http://127.0.0.1:47213/mcp", "abc");
        assertTrue(McpConnect.connected(file));
        Map<String, Object> config = (Map<String, Object>) Json.parse(Files.readString(file));
        assertEquals(12L, config.get("numStartups"));
        String written = Files.readString(file);
        assertTrue(written.contains("1.50"), written);
        assertTrue(written.contains("123456789012345678901234"), written);
        Map<String, Object> servers = (Map<String, Object>) config.get("mcpServers");
        assertTrue(servers.containsKey("outro"));
        Map<String, Object> ours = (Map<String, Object>) servers.get("kvasir");
        assertEquals("http", ours.get("type"));
        assertEquals("Bearer abc", ((Map<String, Object>) ours.get("headers")).get("Authorization"));
        assertTrue(Files.exists(file.resolveSibling(".claude.json.bak")));

        McpConnect.disconnect(file);
        assertFalse(McpConnect.connected(file));
    }

    @Test
    @SuppressWarnings("unchecked")
    void claudeDesktopGetsMcpRemoteInEachSystemsPlace() throws Exception {
        assertEquals(home.resolve("AppData/Roaming/Claude/claude_desktop_config.json"),
                McpConnect.claudeDesktopFile(home, "Windows 11", Map.of()));
        assertEquals(Path.of("C:/Users/l/AppData/Roaming").resolve("Claude").resolve("claude_desktop_config.json"),
                McpConnect.claudeDesktopFile(home, "Windows 11", Map.of("APPDATA", "C:/Users/l/AppData/Roaming")));
        assertEquals(home.resolve("Library/Application Support/Claude/claude_desktop_config.json"),
                McpConnect.claudeDesktopFile(home, "Mac OS X", Map.of()));
        Path linux = McpConnect.claudeDesktopFile(home, "Linux", Map.of());
        assertEquals(home.resolve(".config/Claude/claude_desktop_config.json"), linux);

        McpConnect.connectClaudeDesktop(linux, "http://127.0.0.1:47213/mcp", "abc");
        Map<String, Object> ours = (Map<String, Object>) ((Map<String, Object>) ((Map<String, Object>)
                Json.parse(Files.readString(linux))).get("mcpServers")).get("kvasir");
        assertEquals("npx", ours.get("command"));
        assertEquals(List.of("-y", "mcp-remote", "http://127.0.0.1:47213/mcp", "--header", "Authorization:${SB_AUTH}"), ours.get("args"));
        assertEquals("Bearer abc", ((Map<String, Object>) ours.get("env")).get("SB_AUTH"));
    }

    @Test
    void aBrokenFileIsLeftAsItWas() throws Exception {
        Path file = McpConnect.claudeCodeFile(home);
        Files.writeString(file, "{ quebrado");
        try {
            McpConnect.connectClaudeCode(file, "http://127.0.0.1:1/mcp", "abc");
        } catch (java.io.IOException expected) {
            // Refused.
        }
        assertEquals("{ quebrado", Files.readString(file));
    }

    @Test
    void npxIsFoundOnlyWhereThePathHasIt() throws Exception {
        Path bin = Files.createDirectories(home.resolve("bin"));
        Path empty = Files.createDirectories(home.resolve("empty"));
        assertFalse(McpConnect.hasNpx(empty.toString(), "Linux"));
        assertFalse(McpConnect.hasNpx(null, "Linux"));
        Path npx = Files.writeString(bin.resolve("npx"), "#!/bin/sh\n");
        npx.toFile().setExecutable(true);
        assertTrue(McpConnect.hasNpx(empty + java.io.File.pathSeparator + bin, "Linux"));
    }
}

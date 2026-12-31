package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The robot's menu: the server's switch, Conectar, the tracks with Disponível para agentes and the proposals. No window opens. */
class AiMenuTest {

    @TempDir
    Path root;

    @Test
    void theMenuShowsTheServerTheTracksAndTheProposals() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track calculus = vault.createTrack("Cálculo");
            Track physics = vault.createTrack("Física");
            physics.setAiVisible(true);
            Draft draft = new Draft();
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, calculus.id(), new java.util.LinkedHashMap<>(Map.of("title", "Derivadas"))));
            List<String> did = new ArrayList<>();
            boolean[] running = {false};
            AiMenu.Host host = new AiMenu.Host() {
                @Override
                public boolean running() {
                    return running[0];
                }

                @Override
                public String state() {
                    return running[0] ? "Ligado" : "Desligado";
                }

                @Override
                public void turn(boolean on) {
                    running[0] = on;
                    did.add("turn " + on);
                }

                @Override
                public String connected() {
                    return "Claude Code —";
                }

                @Override
                public String connect() {
                    did.add("connect");
                    return "Claude Code ✓ abra uma nova sessão";
                }

                @Override
                public List<Track> tracks() {
                    return vault.tracks();
                }

                @Override
                public void setAiVisible(Track track, boolean visible) {
                    track.setAiVisible(visible);
                    did.add(track.name() + " " + visible);
                }

                @Override
                public List<Draft.Change> proposals() {
                    return draft.changes();
                }
            };
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    AiMenu menu = new AiMenu(host);
                    menu.build();
                    List<String> texts = menu.texts();
                    assertTrue(texts.contains("Desligado"), texts.toString());
                    assertTrue(texts.contains("Conectar"), texts.toString());
                    assertTrue(texts.contains("Cálculo") && texts.contains("Física"), texts.toString());
                    assertTrue(texts.contains("1"), texts.toString());
                    assertTrue(texts.stream().anyMatch(t -> t.startsWith("Cálculo  ·  ") && t.contains("Derivadas")), texts.toString());

                    List<CheckBox> switches = menu.switches();
                    assertEquals(3, switches.size());
                    assertFalse(switches.get(0).isSelected());
                    switches.get(0).fire();
                    assertTrue(menu.texts().contains("Ligado"));

                    switches = menu.switches();
                    int calculusAt = vault.tracks().indexOf(calculus) + 1;
                    assertFalse(switches.get(calculusAt).isSelected());
                    switches.get(calculusAt).fire();
                    assertTrue(calculus.aiVisible());

                    menu.lookupAll(".button").stream().filter(n -> n instanceof Button b && "Conectar".equals(b.getText()))
                            .map(Button.class::cast).findFirst().orElseThrow().fire();
                    assertEquals(List.of("turn true", "Cálculo true", "connect"), did);
                    assertTrue(menu.texts().contains("Claude Code ✓ abra uma nova sessão"), menu.texts().toString());
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }
}

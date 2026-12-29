package io.github.luanfrombrazil.kvasir.shell;

import javafx.application.Platform;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ring that pulses around the robot while the MCP server is on: three seconds a cycle. No window opens. */
class ModuleBarPulseTest {

    @Test
    void theRingPulsesOnlyWhileItIsOn() throws Exception {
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
                ModuleBar bar = new ModuleBar(List.of(new BarModule("ai", "IA", "bot", null, BarModule.Kind.ACTION, true)),
                        Set.of(), new ModuleBar.Host() {
                    @Override
                    public void open(BarModule module) {
                    }

                    @Override
                    public void hiddenChanged(Set<String> hidden) {
                    }
                });
                assertFalse(bar.pulses("ai"));
                bar.setPulse("ai", Color.ORANGE);
                assertTrue(bar.pulses("ai"));
                assertEquals(3, ModuleBar.PULSE.toSeconds());
                bar.setPulse("ai", null);
                assertFalse(bar.pulses("ai"));
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}

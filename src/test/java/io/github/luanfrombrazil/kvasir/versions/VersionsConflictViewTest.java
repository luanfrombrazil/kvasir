package io.github.luanfrombrazil.kvasir.versions;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Labeled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The row of a track shows its cards in conflict and the author's suggestions (G-1, G-4). */
class VersionsConflictViewTest {

    @TempDir
    Path temp;

    private static List<Labeled> labeled(Node node) {
        List<Labeled> found = new ArrayList<>();
        if (node instanceof Labeled l) {
            found.add(l);
        }
        if (node instanceof javafx.scene.control.ScrollPane scroll && scroll.getContent() != null) {
            found.addAll(labeled(scroll.getContent()));
        } else if (node instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(child -> found.addAll(labeled(child)));
        }
        return found;
    }

    @Test
    void conflictsWaitForASideBeforeJoining() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        // Juntar versões runs git here: a repository of its own, so git never reaches one above.
        assertEquals(0, new ProcessBuilder("git", "init", "-q").directory(temp.toFile()).start().waitFor());
        VaultVersions.Line line = new VaultVersions.Line("t1", "Matemática", temp, Map.of());
        List<String> answered = new ArrayList<>();
        List<String> framed = new ArrayList<>();
        CompletableFuture<Void> gitEnded = new CompletableFuture<>();
        CompletableFuture<List<String>> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                VersionsView view = new VersionsView(new VaultVersions(temp, () -> null, () -> "T"), new VersionsView.Host() {
                    @Override
                    public List<VaultVersions.Line> lines() {
                        return List.of(line);
                    }

                    @Override
                    public void importTrack() {
                    }

                    @Override
                    public Optional<String> publishLink(String name) {
                        return Optional.empty();
                    }

                    @Override
                    public void changed(String trackId) {
                    }

                    @Override
                    public void gitStarted() {
                        framed.add("started");
                    }

                    @Override
                    public void gitDone() {
                        framed.add("done");
                        gitEnded.complete(null);
                    }

                    @Override
                    public List<VaultVersions.Suggestion> suggestions(String trackId) {
                        return answered.isEmpty() ? List.of(new VaultVersions.Suggestion("c3", "c3", "Integrais", Map.of())) : List.of();
                    }

                    @Override
                    public void answerSuggestion(String trackId, String key, boolean accept) {
                        answered.add(key + accept);
                    }
                });
                view.show(List.of(new VersionsView.Row("t1", "Matemática", new VaultVersions.Status(0, 0, 0, 0, true, null))));
                view.conflictsFound("t1", List.of(new VaultVersions.Conflict("c1", "c1", "Limites", List.of("limites.md")),
                        new VaultVersions.Conflict("c2", "c2", "Séries", List.of("series.md"))));
                List<String> texts = new ArrayList<>();
                labeled(view).forEach(l -> texts.add(l.getText()));
                ButtonBase join = (ButtonBase) labeled(view).stream().filter(l -> "Juntar versões".equals(l.getText())).findFirst().orElseThrow();
                texts.add("join:" + join.isDisabled());
                labeled(view).stream().filter(l -> "Manter o meu".equals(l.getText())).map(l -> (ButtonBase) l)
                        .toList().forEach(ButtonBase::fire);
                ButtonBase after = (ButtonBase) labeled(view).stream().filter(l -> "Juntar versões".equals(l.getText())).findFirst().orElseThrow();
                texts.add("join:" + after.isDisabled());
                ((ButtonBase) labeled(view).stream().filter(l -> "✓".equals(l.getText())).findFirst().orElseThrow()).fire();
                texts.add("suggestions:" + labeled(view).stream().anyMatch(l -> "Sugestões do autor".equals(l.getText())));
                after.fire();
                texts.add("framed:" + framed);
                result.complete(texts);
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        List<String> texts = result.get(30, TimeUnit.SECONDS);
        assertTrue(texts.contains("Em conflito"), texts.toString());
        assertTrue(texts.contains("Limites") && texts.contains("Séries"), texts.toString());
        assertTrue(texts.contains("Lado a lado"));
        assertTrue(texts.contains("Sugestões do autor") && texts.contains("Integrais"));
        assertTrue(texts.contains("Versões anteriores"));
        assertEquals(List.of("join:true", "join:false", "suggestions:false"),
                texts.stream().filter(t -> t.startsWith("join:") || t.startsWith("suggestions:")).toList());
        assertEquals(List.of("c3true"), answered);
        // Juntar versões runs git: the app holds what it sees on disk until git is done.
        assertTrue(texts.contains("framed:[started]"), texts.toString());
        gitEnded.get(30, TimeUnit.SECONDS);
        assertEquals(List.of("started", "done"), framed);
    }
}

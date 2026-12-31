package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.config.UserConfig;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The token of GitHub is kept in the user's configuration, outside the vault, and the card editor
 * takes a repository, which frees the shape Projeto (D-109).
 */
class RepositoryAndTokenTest {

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
    void theTokenIsKeptOutsideTheVault() throws IOException {
        assertNull(UserConfig.githubToken());
        UserConfig.setGithubToken("  ghp_abc  ");
        assertEquals("ghp_abc", UserConfig.githubToken());
        assertEquals(user.resolve("user.yaml"), UserConfig.file());
        assertTrue(Files.readString(UserConfig.file()).contains("ghp_abc"));
        assertEquals("ghp_abc", UserConfig.githubTokenOrEnvironment());
        UserConfig.setGithubToken(null);
        assertNull(UserConfig.githubToken());
    }

    @Test
    void theRowOfTheTokenMasksTestsAndRemovesIt() throws Exception {
        UserConfig.setGithubToken("ghp_kept");
        startFx();
        CompletableFuture<Void> done = new CompletableFuture<>();
        List<String> checked = new ArrayList<>();
        Platform.runLater(() -> {
            try {
                HBox row = SettingsPages.githubToken(token -> {
                    checked.add(token);
                    return "luanfrombrazil";
                });
                new Scene(row, 900, 60);
                PasswordField field = (PasswordField) row.lookup(".github-token");
                assertEquals("ghp_kept", field.getText(), "the kept token is shown masked");
                Button test = button(row, "Testar conexão");
                Button remove = button(row, "Remover");
                assertFalse(remove.isDisabled());
                field.setText("ghp_new");
                test.fire();
                waitFor(() -> !checked.isEmpty() && !test.isDisabled(), () -> {
                    try {
                        assertEquals(List.of("ghp_new"), checked);
                        assertEquals("ghp_new", UserConfig.githubToken(), "Testar keeps what was typed");
                        assertTrue(row.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l
                                && l.getText().contains("luanfrombrazil")), "Testar shows whose token it is");
                        remove.fire();
                        assertNull(UserConfig.githubToken());
                        assertTrue(remove.isDisabled());
                        done.complete(null);
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    }
                }, done);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    @Test
    void theEditorTakesARepository() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card card = editor.createCard("Card", null);
            startFx();
            CompletableFuture<Void> done = new CompletableFuture<>();
            List<Card> fetched = new ArrayList<>();
            Platform.runLater(() -> {
                try {
                    CardEditorPane pane = new CardEditorPane(editor, card, new CardEditorPane.Host() {
                        @Override
                        public void edited() {
                        }

                        @Override
                        public void showError(IOException error) {
                            done.completeExceptionally(error);
                        }

                        @Override
                        public void close() {
                        }

                        @Override
                        public void openInnerGraph(Card c) {
                        }

                        @Override
                        public void openNote(Card c) {
                        }

                        @Override
                        public void fetchRepository(Card c) {
                            fetched.add(c);
                        }
                    });
                    new Scene(pane, 600, 900);
                    pane.applyCss();
                    pane.layout();
                    TextField field = (TextField) pane.lookup("#repository-field");
                    field.setText("https://gitlab.com/a/b");
                    field.fireEvent(new javafx.event.ActionEvent());
                    assertFalse(ShapeRules.hasRepository(card), "only a link of GitHub is taken");
                    field.setText("https://github.com/luanfrombrazil/kvasir");
                    field.fireEvent(new javafx.event.ActionEvent());
                    assertTrue(ShapeRules.allowed(card, CardShape.PROJECT));
                    assertEquals(List.of(card), fetched);
                    assertEquals("https://github.com/luanfrombrazil/kvasir",
                            card.property(RepositoryProperty.class).orElseThrow().repository().url());
                    editor.setShape(card, CardShape.PROJECT);
                    editor.removeAll(card, PropertyKind.REPOSITORY);
                    assertFalse(ShapeRules.hasRepository(card));
                    assertEquals(CardShape.TOPIC, TrackGraphBridge.shape(track, card), "without it, no Projeto");
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(30, TimeUnit.SECONDS);
        }
    }

    private static Button button(HBox row, String text) {
        return row.lookupAll(".button").stream().filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(Button.class::cast).findFirst().orElseThrow();
    }

    private static void startFx() {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
    }

    private static void waitFor(java.util.function.BooleanSupplier ready, Runnable then, CompletableFuture<Void> done) {
        long until = System.currentTimeMillis() + 10_000;
        javafx.animation.AnimationTimer timer = new javafx.animation.AnimationTimer() {
            @Override
            public void handle(long now) {
                if (ready.getAsBoolean()) {
                    stop();
                    then.run();
                } else if (System.currentTimeMillis() > until) {
                    stop();
                    done.completeExceptionally(new AssertionError("timed out"));
                }
            }
        };
        timer.start();
    }
}

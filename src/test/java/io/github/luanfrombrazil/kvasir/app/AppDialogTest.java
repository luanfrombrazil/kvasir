package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.AppDialog;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.StageStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The app's one dialog: no frame of the system, the main button highlighted (red when it deletes),
 * Enter for the main answer and Esc for none. Pictures of each one in target/captures. Only runs
 * with: mvn test -Dcapture=true -Dtest=AppDialogTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class AppDialogTest {

    @TempDir
    Path root;

    @Test
    void theDialogsHaveTheLookOfTheApp() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            CompletableFuture<Void> done = new CompletableFuture<>();
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            Platform.runLater(() -> {
                javafx.stage.Stage stage = new javafx.stage.Stage();
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    stage.setScene(scene);
                    stage.show();
                    Path folder = Files.createDirectories(Path.of("target", "captures"));

                    // Apagar trilha: red, free only when the name is typed; Enter then answers it.
                    AppDialog delete = view.tracks.trackNameDialog(track);
                    List<String> answers = new ArrayList<>();
                    delete.show(answers::add);
                    expect(delete.stage().getStyle() == StageStyle.TRANSPARENT, "the dialog has the frame of the system");
                    Button red = delete.buttons().getLast();
                    expect(red.getStyleClass().contains("app-dialog-danger"), "Apagar is not red");
                    expect(delete.buttons().getFirst().getStyleClass().contains("app-dialog-secondary"), "Cancelar is not neutral");
                    expect(red.isDisabled(), "Apagar is free before the name is typed");
                    TextField typed = (TextField) delete.stage().getScene().getRoot().lookup(".text-field");
                    typed.setText("Cálculo");
                    expect(!red.isDisabled(), "Apagar did not free itself");
                    capture(delete, folder.resolve("dialogo-apagar-trilha.png"));
                    press(delete, KeyCode.ENTER);
                    expect(answers.equals(List.of("delete")), "Enter did not answer Apagar: " + answers);

                    // Esc gives no answer.
                    AppDialog again = view.tracks.trackNameDialog(track);
                    again.show(answers::add);
                    press(again, KeyCode.ESCAPE);
                    expect(answers.size() == 2 && answers.get(1) == null, "Esc answered: " + answers);

                    // Adicionar arquivo, as in the Figma.
                    MainView.FileDrop[] picked = {MainView.FileDrop.MOVE};
                    AppDialog file = view.fileDropDialog(picked, new CheckBox("Não perguntar mais"));
                    file.show(answers::add);
                    javafx.scene.control.ToggleButton second = (javafx.scene.control.ToggleButton)
                            file.stage().getScene().getRoot().lookupAll(".app-dialog-option").toArray()[1];
                    second.fire();
                    expect(picked[0] == MainView.FileDrop.PATH_ONLY, "the second choice was not taken");
                    expect(file.buttons().getLast().getStyleClass().contains("app-dialog-primary"), "Adicionar is not blue");
                    capture(file, folder.resolve("dialogo-adicionar-arquivo.png"));
                    file.answer("add");
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                } finally {
                    stage.close();
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static void press(AppDialog dialog, KeyCode key) {
        Event.fireEvent(dialog.stage().getScene().getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key,
                false, false, false, false));
    }

    static void capture(AppDialog dialog, Path file) throws java.io.IOException {
        Scene scene = dialog.stage().getScene();
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        javafx.scene.SnapshotParameters parameters = new javafx.scene.SnapshotParameters();
        parameters.setFill(javafx.scene.paint.Color.web("#1e1f22"));
        javafx.scene.image.WritableImage image = scene.getRoot().snapshot(parameters, null);
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage((int) image.getWidth(),
                (int) image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < output.getHeight(); y++) {
            for (int x = 0; x < output.getWidth(); x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        javax.imageio.ImageIO.write(output, "png", file.toFile());
    }

    private static void expect(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}

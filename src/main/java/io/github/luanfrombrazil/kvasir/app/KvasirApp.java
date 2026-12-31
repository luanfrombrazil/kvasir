package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.desk.TrayDesk;
import io.github.luanfrombrazil.kvasir.desk.WindowsKeys;
import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.update.AppUpdate;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.vault.VaultInUseException;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DataFormat;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.prefs.Preferences;

/** Opens the last vault, or asks for one. */
public class KvasirApp extends Application {

    private static final String LAST_VAULT = "lastVault";

    private final Preferences preferences = preferences();

    /** The app's preferences; those kept under the old name (SecondBrain) come along once. */
    static Preferences preferences() {
        Preferences now = Preferences.userNodeForPackage(KvasirApp.class);
        try {
            String old = "/io/github/luanfrombrazil/secondbrain/app";
            if (now.keys().length == 0 && Preferences.userRoot().nodeExists(old)) {
                Preferences before = Preferences.userRoot().node(old);
                for (String key : before.keys()) {
                    now.put(key, before.get(key, ""));
                }
                now.flush();
            }
        } catch (java.util.prefs.BackingStoreException e) {
            // Nothing to bring: the vault is asked for again.
        }
        return now;
    }
    private final Label message = new Label();
    private Stage window;
    private Vault vault;
    private MainView mainView;
    private TrayDesk tray;
    private WindowsKeys keys;
    private UpdateNotice update;
    /** What installs a new version, run once the app has closed. */
    private List<String> afterClose = List.of();
    private final Timeline clock = new Timeline();

    @Override
    public void start(Stage stage) {
        Log.toFile(io.github.luanfrombrazil.kvasir.config.UserConfig.file().getParent());
        io.github.luanfrombrazil.kvasir.ui.Fonts.load();
        // The theme first: what is built after reads its colors.
        io.github.luanfrombrazil.kvasir.ui.Themes.install();
        io.github.luanfrombrazil.kvasir.ui.PopupShadows.install();
        io.github.luanfrombrazil.kvasir.ui.PopupShadows.setShown(io.github.luanfrombrazil.kvasir.config.UserConfig.shadows());
        CustomTheme.load();
        io.github.luanfrombrazil.kvasir.ui.Themes.setFade(io.github.luanfrombrazil.kvasir.config.UserConfig.readerFade(),
                io.github.luanfrombrazil.kvasir.config.UserConfig.readerFadeSeconds(
                        io.github.luanfrombrazil.kvasir.ui.Themes.FADE_SECONDS));
        io.github.luanfrombrazil.kvasir.ui.Themes.setFlashWarning(io.github.luanfrombrazil.kvasir.config.UserConfig.flashWarning());
        io.github.luanfrombrazil.kvasir.reader.PageStyles.load(io.github.luanfrombrazil.kvasir.config.UserConfig.pageStyles());
        io.github.luanfrombrazil.kvasir.ui.Themes.use(
                io.github.luanfrombrazil.kvasir.ui.Themes.Theme.of(io.github.luanfrombrazil.kvasir.config.UserConfig.theme()),
                io.github.luanfrombrazil.kvasir.config.UserConfig.highContrast());
        window = stage;
        // The app draws its own title bar (as VS Code and Obsidian do); WindowFrame moves,
        // resizes and snaps the window in its place.
        window.initStyle(javafx.stage.StageStyle.UNDECORATED);
        window.getIcons().add(new javafx.scene.image.Image(getClass().getResource("kvasir.png").toExternalForm()));
        Scene scene = new Scene(startScreen(), 1500, 900);
        scene.getStylesheets().add(getClass().getResource("kvasir.css").toExternalForm());
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeResizable(window, scene);
        io.github.luanfrombrazil.kvasir.ui.PopupGuard.install(scene);
        window.setTitle("Kvasir");
        window.setScene(scene);
        javafx.application.Platform.setImplicitExit(false);
        // With a vault open, closing the window leaves the app in the tray, where its reminders go on.
        window.setOnCloseRequest(e -> {
            e.consume();
            if (tray != null && mainView != null) {
                window.hide();
            } else {
                javafx.application.Platform.exit();
            }
        });
        window.show();

        String last = preferences.get(LAST_VAULT, null);
        if (last != null && Files.isDirectory(Path.of(last))) {
            openVault(Path.of(last));
        }
    }

    private Parent startScreen() {
        Label title = new Label("Kvasir");
        title.getStyleClass().add("group-title");
        Button create = new Button("Criar novo acervo");
        create.setOnAction(e -> chooseFolder("Diretório"));
        Button open = new Button("Abrir uma pasta existente");
        open.setOnAction(e -> chooseFolder("Escolha a pasta do acervo"));
        message.getStyleClass().add("label-text");
        VBox box = new VBox(12, title, create, open, message);
        box.setAlignment(Pos.CENTER);

        // Before a vault is open the window still needs its bar: drag, minimize, maximize, close.
        Label name = new Label("Kvasir");
        name.getStyleClass().add("label-text");
        javafx.scene.layout.Pane space = new javafx.scene.layout.Pane();
        javafx.scene.layout.HBox.setHgrow(space, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox bar = new javafx.scene.layout.HBox(6, name, space, MainView.windowButtons());
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().addAll("track-bar", "start-bar");
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(bar);
        javafx.scene.layout.BorderPane screen = new javafx.scene.layout.BorderPane(box);
        screen.setTop(bar);
        screen.getStyleClass().add("app-frame");
        return screen;
    }

    private void chooseFolder(String title) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        File folder = chooser.showDialog(window);
        if (folder != null) {
            openVault(folder.toPath());
        }
    }

    private void openVault(Path folder) {
        Vault opened = null;
        try {
            opened = Vault.open(folder);
            MainView view = new MainView(opened);
            vault = opened;
            mainView = view;
            window.getScene().setRoot(mainView);
            window.setTitle("Kvasir · " + folder.getFileName());
            preferences.put(LAST_VAULT, folder.toString());
            mainView.warnUnreadable(vault.unreadable());
            stayInTray();
        } catch (VaultInUseException e) {
            callOther(folder);
        } catch (IOException | RuntimeException e) {
            Log.error("Abrir o acervo " + folder, e);
            if (opened != null && opened != vault) {
                try {
                    opened.close();
                } catch (IOException ignored) {
                    // the lock goes with the app
                }
            }
            message.setText("Não foi possível abrir o acervo: " + e.getMessage());
        }
    }

    private void stayInTray() {
        if (tray == null) {
            tray = TrayDesk.install(this::showWindow, javafx.application.Platform::exit);
        }
        if (tray != null) {
            mainView.day().setDesk(tray);
        }
        mainView.checkAuthorNews();
        if (update == null) {
            AppUpdate.ofThisApp().ifPresent(found -> {
                update = new UpdateNotice(found, mainView.day(), this::closeThenRun);
                mainView.useUpdates(update);
                update.check();
            });
        }
        if (keys == null) {
            keys = WindowsKeys.listen(Shortcuts.of(Shortcuts.CAPTURE), this::capture, this::captureTaken);
            if (keys != null) {
                // Other keys in Configurações › Atalhos take effect at once.
                Shortcuts.addListener(() -> keys.use(Shortcuts.of(Shortcuts.CAPTURE)));
            }
        }
        clock.getKeyFrames().setAll(new KeyFrame(Duration.seconds(1), e -> {
            mainView.tick(io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.now());
            if (vault.calledByOther()) {
                showWindow();
            }
        }));
        clock.setCycleCount(Animation.INDEFINITE);
        clock.playFromStart();
    }

    private void closeThenRun(List<String> command) {
        afterClose = command;
        javafx.application.Platform.exit();
    }

    /** The keys of the inbox are held by another program: said once for each keys, in the tray. */
    private void captureTaken(javafx.scene.input.KeyCombination taken) {
        Log.warn(Shortcuts.text(taken) + " is taken by another program");
        javafx.application.Platform.runLater(() -> {
            if (tray != null && warnedTaken.add(Shortcuts.text(taken))) {
                tray.notice("Atalho em uso", takenNotice(taken), () -> javafx.application.Platform.runLater(() -> {
                    showWindow();
                    mainView.openSettings(SettingsWindow.ACTIONS, null);
                }));
            }
        });
    }

    static String takenNotice(javafx.scene.input.KeyCombination taken) {
        return Shortcuts.text(taken) + " está em uso por outro programa. Troque em Configurações › Atalhos.";
    }

    private final java.util.Set<String> warnedTaken = new java.util.HashSet<>();

    private void showWindow() {
        window.show();
        window.setIconified(false);
        window.toFront();
        window.requestFocus();
    }

    /** The app already runs, maybe only in the tray: it shows its window, and this one goes away. */
    private void callOther(Path folder) {
        message.setText("Acervo em uso por outra instância.");
        try {
            Path call = Vault.callOther(folder);
            PauseTransition wait = new PauseTransition(Duration.seconds(3));
            wait.setOnFinished(e -> {
                if (!call.toFile().delete()) {
                    javafx.application.Platform.exit();
                }
            });
            wait.play();
        } catch (IOException e) {
            message.setText("Acervo em uso por outra instância.");
        }
    }

    /**
     * The shortcut was pressed in some program. What is selected there is copied through the clipboard,
     * which then gets back what it had.
     */
    private void capture(WindowsKeys pressed) {
        Map<DataFormat, Object> before = onWindow(KvasirApp::clipboard);
        boolean copied = pressed.copySelection();
        javafx.application.Platform.runLater(() -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            String text = clipboard.getString();
            if (copied && before != null) {
                clipboard.setContent(before);
            }
            mainView.day().openCapture(text, window.getScene().getStylesheets());
        });
    }

    private static Map<DataFormat, Object> clipboard() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        Map<DataFormat, Object> content = new HashMap<>();
        for (DataFormat format : List.of(DataFormat.PLAIN_TEXT, DataFormat.HTML, DataFormat.RTF, DataFormat.URL,
                DataFormat.IMAGE, DataFormat.FILES)) {
            Object value = clipboard.hasContent(format) ? clipboard.getContent(format) : null;
            if (value != null) {
                content.put(format, value);
            }
        }
        return content;
    }

    private static <T> T onWindow(Supplier<T> action) {
        CompletableFuture<T> result = new CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (RuntimeException e) {
                result.complete(null);
            }
        });
        return result.join();
    }

    @Override
    public void stop() throws IOException {
        clock.stop();
        if (keys != null) {
            keys.close();
        }
        if (tray != null) {
            tray.close();
        }
        if (mainView != null) {
            mainView.close();
        }
        if (vault != null) {
            vault.close();
        }
        // With the vault free, the new version can open it.
        if (!afterClose.isEmpty()) {
            new ProcessBuilder(afterClose).start();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}

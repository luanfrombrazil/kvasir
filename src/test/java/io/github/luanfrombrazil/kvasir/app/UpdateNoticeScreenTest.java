package io.github.luanfrombrazil.kvasir.app;

import com.sun.net.httpserver.HttpServer;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import io.github.luanfrombrazil.kvasir.update.AppUpdate;
import io.github.luanfrombrazil.kvasir.update.Installation;
import io.github.luanfrombrazil.kvasir.update.Release;
import io.github.luanfrombrazil.kvasir.update.Releases;
import io.github.luanfrombrazil.kvasir.update.Version;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * On screen: a newer Release shows a notice; only Atualizar downloads it, and then the app closes
 * to run the installer. Only runs with:
 * mvn test -Dcapture=true -Dtest=UpdateNoticeScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class UpdateNoticeScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";
    private static final byte[] SETUP = "the new installer".getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path root;

    @Test
    void atualizarDownloadsAndClosesTheAppToInstall() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/Kvasir-0.2.exe", exchange -> {
            exchange.sendResponseHeaders(200, SETUP.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(SETUP);
            }
        });
        server.start();
        boolean warned = Themes.flashWarning();
        Path downloads = Files.createDirectories(root.resolve("temp"));
        Release release = new Release(Version.of("v0.2").orElseThrow(), "Kvasir-0.2.exe",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/Kvasir-0.2.exe");
        AppUpdate update = new AppUpdate(Version.of("0.1").orElseThrow(), new Installation.WindowsSetup(downloads),
                new Releases(() -> "[]"));
        AtomicReference<List<String>> ran = new AtomicReference<>();
        try (Vault vault = Vault.open(Files.createDirectories(root.resolve("acervo")))) {
            MainView[] view = new MainView[1];
            Hands.play(() -> {
                Themes.setFlashWarning(false);
                view[0] = new MainView(vault);
                return view[0];
            }, 1200, 800, CSS, hands -> {
                hands.then(() -> new UpdateNotice(update, view[0].day(), ran::set).offer(release));
                hands.pause(20);
                hands.check(() -> titles(view[0]).equals(List.of("Kvasir 0.2")), () -> "shown: " + titles(view[0]));
                hands.check(() -> ran.get() == null, () -> "it downloaded before Atualizar");
                hands.capture("atualizacao-aviso.png");
                hands.click(() -> atualizar(view[0]));
                hands.pause(120);
                hands.check(() -> ran.get() != null, () -> "Atualizar did not close the app to install");
                hands.then(() -> view[0].attempt(view[0]::close));
            });
            assertEquals(List.of(downloads.resolve("Kvasir-0.2.exe").toString()), ran.get());
            assertEquals("the new installer", Files.readString(downloads.resolve("Kvasir-0.2.exe")));
        } finally {
            Themes.setFlashWarning(warned);
            server.stop(0);
        }
    }

    @Test
    void geralShowsBothVersionsAndAtualizar() throws Exception {
        String answer = """
                [{"tag_name": "v0.2", "assets": [{"name": "Kvasir-0.2.exe", "browser_download_url": "http://127.0.0.1:9/Kvasir-0.2.exe"}]}]""";
        boolean warned = Themes.flashWarning();
        AppUpdate update = new AppUpdate(Version.of("0.1").orElseThrow(), new Installation.WindowsSetup(root),
                new Releases(() -> answer));
        AtomicReference<List<String>> ran = new AtomicReference<>();
        try (Vault vault = Vault.open(Files.createDirectories(root.resolve("acervo")))) {
            MainView[] view = new MainView[1];
            Hands.play(() -> {
                Themes.setFlashWarning(false);
                view[0] = new MainView(vault);
                return view[0];
            }, 1200, 800, CSS, hands -> {
                hands.then(() -> {
                    view[0].useUpdates(new UpdateNotice(update, view[0].day(), ran::set));
                    view[0].openSettings(SettingsWindow.GENERAL, null);
                });
                hands.pause(40);
                hands.check(() -> hands.shows("Versão instalada") && hands.shows("0.1") && hands.shows("0.2"),
                        () -> "Geral does not show both versions");
                hands.check(() -> hands.shows("Atualizar"), () -> "Geral does not offer Atualizar");
                hands.capture("atualizacao-configuracoes.png");
                hands.then(() -> view[0].settingsWindow().hide());
                hands.then(() -> view[0].attempt(view[0]::close));
            });
            assertEquals(null, ran.get());
        } finally {
            Themes.setFlashWarning(warned);
        }
    }

    private static List<String> titles(MainView view) {
        return view.day().board().lookupAll(".notice-title").stream().map(node -> ((Label) node).getText()).toList();
    }

    private static Node atualizar(MainView view) {
        return view.day().board().lookupAll(".button").stream()
                .filter(node -> node instanceof Button button && "Atualizar".equals(button.getText()))
                .findFirst().orElseThrow();
    }
}

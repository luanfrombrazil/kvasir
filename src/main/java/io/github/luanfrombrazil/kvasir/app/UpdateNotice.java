package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.reminder.NoticeBoard;
import io.github.luanfrombrazil.kvasir.update.AppUpdate;
import io.github.luanfrombrazil.kvasir.update.Release;
import io.github.luanfrombrazil.kvasir.update.Version;
import javafx.application.Platform;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Ao abrir: the notice that a newer Kvasir is on GitHub, and the same news in Configurações › Geral
 * for whoever missed it. Only Atualizar downloads it; then the app closes and the new version is
 * installed and opened.
 */
final class UpdateNotice {

    private static final String KEY = "app-update";
    private static final String PLACE = "Atualização";

    private final AppUpdate update;
    private final DayBridge day;
    private final Consumer<List<String>> closeThenRun;

    /** @param closeThenRun closes the app and then runs the command that installs the new version */
    UpdateNotice(AppUpdate update, DayBridge day, Consumer<List<String>> closeThenRun) {
        this.update = update;
        this.day = day;
        this.closeThenRun = closeThenRun;
    }

    Version running() {
        return update.running();
    }

    /** Looks away from the window; says nothing when there is no news or no network. */
    void check() {
        latest(found -> found.ifPresent(this::offer), e -> Log.warn("Atualização não verificada: " + e.getMessage()));
    }

    /**
     * Asks GitHub away from the window and answers on it.
     *
     * @param found  the Release newer than this version, or empty when this one is the latest
     * @param failed the network or GitHub did not answer
     */
    void latest(Consumer<Optional<Release>> found, Consumer<IOException> failed) {
        Thread.ofVirtual().start(() -> {
            try {
                Optional<Release> newer = update.check();
                Platform.runLater(() -> found.accept(newer));
            } catch (IOException e) {
                Platform.runLater(() -> failed.accept(e));
            }
        });
    }

    void offer(Release release) {
        day.appNotice(KEY, PLACE, "Kvasir " + release.version(), "Nova versão disponível", "Atualizar",
                () -> download(release));
    }

    /** Downloads it, with a notice while it comes, and closes the app to install it. */
    void download(Release release) {
        day.board().show(new NoticeBoard.Notice(KEY, PLACE, "Baixando Kvasir " + release.version(),
                release.fileName(), null, List.of()));
        Thread.ofVirtual().start(() -> {
            try {
                List<String> install = update.download(release);
                Platform.runLater(() -> closeThenRun.accept(install));
            } catch (IOException e) {
                Log.error("Baixar " + release.url(), e);
                Platform.runLater(() -> day.appNotice(KEY, PLACE, "Não foi possível atualizar", e.getMessage(),
                        "Tentar de novo", () -> download(release)));
            }
        });
    }
}

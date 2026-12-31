package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.reminder.NoticeBoard;
import io.github.luanfrombrazil.kvasir.update.AppUpdate;
import io.github.luanfrombrazil.kvasir.update.Release;
import javafx.application.Platform;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

/**
 * Ao abrir: the notice that a newer Kvasir is on GitHub. Only Atualizar downloads it; then the app
 * closes and the new version is installed and opened.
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

    /** Looks away from the window; says nothing when there is no news or no network. */
    void check() {
        Thread.ofVirtual().start(() -> {
            try {
                update.check().ifPresent(release -> Platform.runLater(() -> offer(release)));
            } catch (IOException e) {
                Log.warn("Atualização não verificada: " + e.getMessage());
            }
        });
    }

    void offer(Release release) {
        day.appNotice(KEY, PLACE, "Kvasir " + release.version(), "Nova versão disponível", "Atualizar",
                () -> download(release));
    }

    private void download(Release release) {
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

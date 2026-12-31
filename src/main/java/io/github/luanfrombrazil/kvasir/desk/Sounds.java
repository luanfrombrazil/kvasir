package io.github.luanfrombrazil.kvasir.desk;

import java.nio.file.Files;
import java.nio.file.Path;

/** Plays the sound of a thing: the file of Configurações › Notificações, or the beep of the desk. */
public final class Sounds {

    private Sounds() {
    }

    public static void play(NoticeSettings.Sound sound, Desk desk) {
        NoticeSettings settings = NoticeSettings.current();
        if (!playFile(settings.file(sound), settings.volume())) {
            desk.sound();
        }
    }

    /** Plays that file at that volume; false when there is none, or it cannot be played. */
    public static boolean playFile(String file, int volume) {
        if (file == null || file.isBlank() || !Files.isRegularFile(Path.of(file))) {
            return false;
        }
        try {
            javafx.scene.media.AudioClip clip = new javafx.scene.media.AudioClip(Path.of(file).toUri().toString());
            clip.setVolume(volume / 100.0);
            clip.play();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}

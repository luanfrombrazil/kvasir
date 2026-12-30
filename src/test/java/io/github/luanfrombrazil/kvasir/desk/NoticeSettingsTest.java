package io.github.luanfrombrazil.kvasir.desk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Configurações › Notificações, kept and read back; a sound with no file is the beep. */
class NoticeSettingsTest {

    @Test
    void theSettingsComeBackAndEachThingHasItsSound() {
        NoticeSettings settings = NoticeSettings.DEFAULT.withFlags(false, false, false, true).withTimes(15, 30)
                .withVolume(40).withFile(NoticeSettings.Sound.BREAK, "/sons/pausa.wav")
                .withFile(NoticeSettings.Sound.FOCUS, "/sons/foco.mp3");
        assertEquals(settings, NoticeSettings.fromData(settings.toData()));
        assertEquals("", settings.file(NoticeSettings.Sound.NOTICE));
        assertEquals("/sons/pausa.wav", settings.file(NoticeSettings.Sound.BREAK));
        assertEquals("/sons/foco.mp3", settings.file(NoticeSettings.Sound.FOCUS));
        assertEquals(NoticeSettings.DEFAULT, NoticeSettings.fromData(null));
        assertFalse(Sounds.playFile("", 80), "no file: the beep");
        assertFalse(Sounds.playFile("/não/existe.wav", 80));
    }
}

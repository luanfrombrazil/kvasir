package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

/** How the screens show an item: the color of its phase and where it stands. */
public final class Phases {

    private Phases() {
    }

    /** Novo blue, Aprendendo amber, Revisão green, Reaprendendo red. */
    public static String color(Phase phase) {
        return switch (phase) {
            case NEW -> "#3574f0";
            case LEARNING -> "#b07d12";
            case REVIEW -> "#3a8f5c";
            case RELEARNING -> "#e5484d";
        };
    }

    /** "Novo · ainda não estudado", "Aprendendo · em 10 min", "Revisão · vence em 4 dias". */
    public static String describe(ReviewItem item, Instant now, LocalDate today) {
        String when;
        if (item.phase() == Phase.NEW || item.due() == null) {
            when = "ainda não estudado";
        } else if (!item.due().isAfter(now)) {
            when = "vence agora";
        } else if (item.phase() == Phase.REVIEW) {
            when = "vence em " + Scheduler.describe(Duration.between(now, item.due()));
        } else {
            when = "em " + Scheduler.describe(Duration.between(now, item.due()));
        }
        String text = item.phase().label() + " · " + when;
        if (item.buried() != null && today.isBefore(item.buried())) {
            text += " · sepultado";
        }
        return text;
    }
}

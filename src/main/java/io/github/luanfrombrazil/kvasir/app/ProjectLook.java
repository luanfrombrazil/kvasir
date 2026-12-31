package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A forma do Projeto no grafo (D-109): o repositório, as linguagens e há quanto tempo mudou. */
final class ProjectLook {

    private ProjectLook() {
    }

    /** The repository of a Projeto (D-109); before its data, the name in its link. */
    static Look.Project project(Card card, java.time.Instant now) {
        var repository = card.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.RepositoryProperty::repository).orElse(null);
        if (repository == null) {
            return new Look.Project(null, card.title(), null, null, null, null, 0, 0, 0, List.of(), null, List.of(),
                    null, null);
        }
        String[] named = io.github.luanfrombrazil.kvasir.project.GitHub.repository(repository.url())
                .orElse(new String[]{null, null});
        String owner = repository.owner() != null ? repository.owner() : named[0];
        String name = repository.name() != null ? repository.name() : named[1] != null ? named[1] : card.title();
        return new Look.Project(owner, name, repository.commitMessage(), repository.commitSha(), repository.branch(),
                ago(repository.commitDate(), now), repository.stars(), repository.issues(), repository.pulls(),
                languages(repository.languages()), repository.description(), repository.topics(), repository.readme(),
                repository.url());
    }

    /** The languages with their share, the largest first; past the fourth they are one "Outras". */
    static List<Look.Language> languages(Map<String, Long> bytes) {
        double total = bytes.values().stream().mapToLong(Long::longValue).sum();
        List<Look.Language> languages = new ArrayList<>();
        if (total <= 0) {
            return languages;
        }
        double others = 0;
        int i = 0;
        for (var entry : bytes.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).toList()) {
            double share = entry.getValue() / total;
            if (i++ < 4 && share >= 0.01) {
                languages.add(new Look.Language(entry.getKey(), share,
                        Color.web(io.github.luanfrombrazil.kvasir.project.GitHub.colorOf(entry.getKey()))));
            } else {
                others += share;
            }
        }
        if (others >= 0.01) {
            languages.add(new Look.Language("Outras", others, Color.web(io.github.luanfrombrazil.kvasir.project.GitHub.OTHER)));
        }
        return languages;
    }

    /** "há 5 min", "há 2 h", "ontem", "há 3 dias" or the day, from an ISO instant. */
    static String ago(String instant, java.time.Instant now) {
        if (instant == null) {
            return null;
        }
        java.time.Instant then;
        try {
            then = java.time.Instant.parse(instant);
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
        long minutes = Math.max(0, java.time.Duration.between(then, now).toMinutes());
        if (minutes < 1) {
            return "agora";
        }
        if (minutes < 60) {
            return "há " + minutes + " min";
        }
        if (minutes < 24 * 60) {
            return "há " + minutes / 60 + " h";
        }
        long days = minutes / (24 * 60);
        if (days == 1) {
            return "ontem";
        }
        if (days < 30) {
            return "há " + days + " dias";
        }
        LocalDate day = then.atZone(CalendarSettings.appZone()).toLocalDate();
        return String.format("%02d/%02d/%d", day.getDayOfMonth(), day.getMonthValue(), day.getYear());
    }
}

package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.data.Look;

import java.time.LocalDate;

/** For tests outside the package: what the Atividade expanded decides about the deadline. */
public final class ExpandedActivityAccess {

    private ExpandedActivityAccess() {
    }

    public static boolean overdue(Look.Task look) {
        return ExpandedActivity.overdue(look);
    }

    public static String lateFor(LocalDate due, LocalDate today) {
        return ExpandedActivity.lateFor(due, today);
    }
}

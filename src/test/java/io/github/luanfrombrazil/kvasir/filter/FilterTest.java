package io.github.luanfrombrazil.kvasir.filter;

import io.github.luanfrombrazil.kvasir.filter.Filter.Choice;
import io.github.luanfrombrazil.kvasir.filter.Filter.Dates;
import io.github.luanfrombrazil.kvasir.filter.Filter.Group;
import io.github.luanfrombrazil.kvasir.filter.Filter.Join;
import io.github.luanfrombrazil.kvasir.filter.Filter.Number;
import io.github.luanfrombrazil.kvasir.filter.Filter.Operator;
import io.github.luanfrombrazil.kvasir.filter.Filter.Rule;
import io.github.luanfrombrazil.kvasir.filter.Filter.Text;
import io.github.luanfrombrazil.kvasir.filter.Filter.Value;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FilterTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    private static Map<String, Value> card(String state, String type, String semester) {
        Map<String, Value> values = new HashMap<>();
        values.put("state", new Choice(Set.of(state)));
        if (type != null) {
            values.put("type", new Choice(Set.of(type)));
        }
        if (semester != null) {
            values.put("selection:semester", new Choice(Set.of(semester)));
        }
        return values;
    }

    private static boolean accepts(Filter.Condition condition, Map<String, Value> values) {
        return Filter.accepts(condition, values::get, TODAY);
    }

    @Test
    void theScreensExampleJoinsItsRulesWithE() {
        // Estado não é Concluído E Tipo é Disciplina E Semestre é um de 2026/2, 2027/1
        Group filter = new Group(Join.ALL, false, List.of(
                new Rule("state", Operator.IS_NOT, List.of("done")),
                new Rule("type", Operator.IS, List.of("course")),
                new Rule("selection:semester", Operator.ANY_OF, List.of("2026-2", "2027-1"))));
        assertTrue(accepts(filter, card("doing", "course", "2026-2")));
        assertFalse(accepts(filter, card("done", "course", "2026-2")));
        assertFalse(accepts(filter, card("doing", "lab", "2026-2")));
        assertFalse(accepts(filter, card("doing", "course", "2025-1")));
        // Without a semester the card counts as empty, and a rule on Semestre leaves it out.
        assertFalse(accepts(filter, card("doing", "course", null)));
    }

    @Test
    void groupsGiveTheLogicAndCanBeNegated() {
        // Tipo é Disciplina E (Estado é Em andamento OU tem data nos próximos 7 dias)
        Group soon = new Group(Join.ANY, false, List.of(
                new Rule("state", Operator.IS, List.of("doing")),
                new Rule("date", Operator.NEXT_DAYS, List.of("7"))));
        Group filter = new Group(Join.ALL, false, List.of(new Rule("type", Operator.IS, List.of("course")), soon));
        Map<String, Value> waiting = card("todo", "course", null);
        assertFalse(accepts(filter, waiting));
        waiting.put("date", new Dates(List.of(TODAY.minusDays(2), TODAY.plusDays(5))));
        assertTrue(accepts(filter, waiting));
        assertTrue(accepts(filter, card("doing", "course", null)));
        assertFalse(accepts(new Group(Join.ALL, true, List.of(soon)), card("doing", "course", null)));
        assertTrue(accepts(Group.EMPTY, card("doing", null, null)));
        assertTrue(Filter.isEmpty(Group.EMPTY));
        assertFalse(Filter.isEmpty(filter));
        assertEquals(3, Filter.ruleCount(filter));
    }

    @Test
    void eachKindHasItsOperators() {
        Map<String, Value> values = Map.of(
                "title", new Text("Regra da Cadeia"),
                "progress", new Number(40),
                "date", new Dates(List.of(LocalDate.of(2026, 12, 20))));
        assertTrue(accepts(new Rule("title", Operator.CONTAINS, List.of("cadeia")), values));
        assertTrue(accepts(new Rule("title", Operator.STARTS_WITH, List.of("regra")), values));
        assertFalse(accepts(new Rule("title", Operator.NOT_CONTAINS, List.of("CADEIA")), values));
        assertTrue(accepts(new Rule("progress", Operator.GREATER, List.of("30")), values));
        assertTrue(accepts(new Rule("progress", Operator.BETWEEN, List.of("50", "10")), values));
        assertFalse(accepts(new Rule("progress", Operator.LESS, List.of("40")), values));
        assertTrue(accepts(new Rule("date", Operator.AFTER, List.of("2026-12-19")), values));
        assertTrue(accepts(new Rule("date", Operator.BETWEEN, List.of("2026-12-01", "2026-12-31")), values));
        assertFalse(accepts(new Rule("date", Operator.NEXT_DAYS, List.of("7")), values));
        assertTrue(accepts(new Rule("missing", Operator.EMPTY, List.of()), values));
        assertTrue(accepts(new Rule("title", Operator.NOT_EMPTY, List.of()), values));
        assertFalse(accepts(new Rule("missing", Operator.IS_NOT, List.of("x")), values));
        assertEquals(List.of(Operator.IS, Operator.IS_NOT, Operator.ANY_OF, Operator.NONE_OF, Operator.EMPTY,
                Operator.NOT_EMPTY), Operator.of(Filter.Kind.SELECTION));
    }

    @Test
    void theFilterSurvivesTheTrackFile() {
        Group filter = new Group(Join.ALL, false, List.of(
                new Rule("state", Operator.IS_NOT, List.of("done")),
                new Group(Join.ANY, true, List.of(new Rule("date", Operator.NEXT_DAYS, List.of("7")),
                        new Rule("title", Operator.EMPTY, List.of())))));
        assertEquals(filter, Filter.rootFromData(filter.toData()));
        assertEquals(Group.EMPTY, Filter.rootFromData(null));
        // A rule with an operator the app no longer knows is dropped, the rest stays.
        Map<String, Object> data = new HashMap<>(filter.toData());
        data.put("rules", List.of(Map.of("field", "state", "op", "WHATEVER"),
                new Rule("state", Operator.IS, List.of("doing")).toData()));
        assertEquals(new Group(Join.ALL, false, List.of(new Rule("state", Operator.IS, List.of("doing")))),
                Filter.rootFromData(data));
    }

    @Test
    void anOperatorChangedKeepsOnlyTheValuesItCanRead() {
        // A day means nothing to "nos próximos dias", which counts days: it goes, and the view is not left empty.
        assertEquals(List.of(), Filter.valuesFor(Operator.BEFORE, Operator.NEXT_DAYS, List.of("2027-01-08")));
        assertEquals(List.of("2027-01-08"), Filter.valuesFor(Operator.BEFORE, Operator.BETWEEN, List.of("2027-01-08")));
        assertEquals(List.of("2027-01-08"), Filter.valuesFor(Operator.BETWEEN, Operator.AFTER, List.of("2027-01-08", "2027-02-01")));
        assertEquals(List.of(), Filter.valuesFor(Operator.ANY_OF, Operator.EMPTY, List.of("a", "b")));
    }

    @Test
    void aGroupLeftBlankIsNeutralEvenNegated() {
        Group blank = new Group(Join.ALL, true, List.of());
        assertTrue(accepts(new Group(Join.ALL, false, List.of(blank)), card("doing", null, null)), "a negated blank group hid everything");
        assertTrue(Filter.isEmpty(new Group(Join.ALL, false, List.of(blank))), "a negated blank group counts as a filter");
        // OU with a blank group: the blank one lets nothing through by itself.
        Group any = new Group(Join.ANY, false, List.of(new Rule("state", Operator.IS, List.of("done")), Group.EMPTY));
        assertFalse(accepts(any, card("doing", null, null)), "a blank group in an OU let everything pass");
    }

    @Test
    void aHugeNumberOfNextDaysIsEveryDayAhead() {
        Map<String, Value> later = card("todo", null, null);
        later.put("date", new Dates(List.of(TODAY.plusYears(30))));
        assertTrue(accepts(new Rule("date", Operator.NEXT_DAYS, List.of("99999999999999")), later));
    }
}

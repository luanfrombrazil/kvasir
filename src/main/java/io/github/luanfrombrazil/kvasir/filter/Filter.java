package io.github.luanfrombrazil.kvasir.filter;

import io.github.luanfrombrazil.kvasir.text.Fold;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * A filter with rules (modelagem 2.3.1): rules on properties, joined by E or OU, in groups that may
 * hold other groups and may be negated. It knows nothing of cards: whoever asks gives, for each
 * field, the value the thing being tested has.
 */
public final class Filter {

    /** How the rules of a group are joined: all of them (E) or any of them (OU). */
    public enum Join {
        ALL("E"), ANY("OU");

        private final String label;

        Join(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** What kind of value a field holds; it decides which operators the field offers. */
    public enum Kind {
        SELECTION, TEXT, NUMBER, DATE
    }

    public enum Operator {
        IS("é", 1), IS_NOT("não é", 1), ANY_OF("é um de", -1), NONE_OF("não é nenhum de", -1),
        CONTAINS("contém", 1), NOT_CONTAINS("não contém", 1), STARTS_WITH("começa com", 1),
        EQUALS("igual a", 1), GREATER("maior que", 1), LESS("menor que", 1),
        BEFORE("antes de", 1), AFTER("depois de", 1), BETWEEN("entre", 2), NEXT_DAYS("nos próximos dias", 1),
        EMPTY("está vazia", 0), NOT_EMPTY("não está vazia", 0);

        private final String label;
        private final int arity;

        Operator(String label, int values) {
            this.label = label;
            this.arity = values;
        }

        public String label() {
            return label;
        }

        /** How many values it asks for: none, one, two, or any number (-1). */
        public int arity() {
            return arity;
        }

        /** The operators a field of that kind offers, the ones that look at emptiness last. */
        public static List<Operator> of(Kind kind) {
            List<Operator> operators = new ArrayList<>(switch (kind) {
                case SELECTION -> List.of(IS, IS_NOT, ANY_OF, NONE_OF);
                case TEXT -> List.of(CONTAINS, NOT_CONTAINS, STARTS_WITH);
                case NUMBER -> List.of(EQUALS, GREATER, LESS, BETWEEN);
                case DATE -> List.of(BEFORE, AFTER, BETWEEN, NEXT_DAYS);
            });
            operators.add(EMPTY);
            operators.add(NOT_EMPTY);
            return operators;
        }
    }

    /** A value of a field. A thing without the property has none, and counts as "está vazia". */
    public sealed interface Value {
    }

    /** The options chosen, by id: the state, the type or a selection. */
    public record Choice(Set<String> ids) implements Value {
    }

    public record Text(String text) implements Value {
    }

    public record Number(double number) implements Value {
    }

    /** Every date the thing has; a date rule holds when any of them does. */
    public record Dates(List<LocalDate> days) implements Value {
    }

    /** A rule or a group of them. */
    public sealed interface Condition {
        Map<String, Object> toData();
    }

    /**
     * @param field  the key of the property it looks at, as the fields of the asker name it
     * @param values what it compares with: option ids, text, numbers, days as yyyy-MM-dd, or N days
     */
    public record Rule(String field, Operator operator, List<String> values) implements Condition {

        public Rule {
            values = List.copyOf(values);
        }

        @Override
        public Map<String, Object> toData() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("field", field);
            data.put("op", operator.name());
            if (!values.isEmpty()) {
                data.put("values", values);
            }
            return data;
        }
    }

    public record Group(Join join, boolean negated, List<Condition> conditions) implements Condition {

        public static final Group EMPTY = new Group(Join.ALL, false, List.of());

        public Group {
            conditions = List.copyOf(conditions);
        }

        @Override
        public Map<String, Object> toData() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("join", join.name());
            if (negated) {
                data.put("not", true);
            }
            data.put("rules", conditions.stream().map(Condition::toData).toList());
            return data;
        }
    }

    private Filter() {
    }

    /**
     * The values a rule keeps when its operator changes: the ones the new operator reads the same
     * way, as many as it asks for. A day means nothing to "nos próximos dias", which counts days.
     */
    public static List<String> valuesFor(Operator from, Operator to, List<String> values) {
        if (to.arity() == 0 || (from == Operator.NEXT_DAYS) != (to == Operator.NEXT_DAYS)) {
            return List.of();
        }
        return to.arity() < 0 || values.size() <= to.arity() ? values : values.subList(0, to.arity());
    }

    /**
     * Whether the thing, whose values the function gives by field, passes the condition today. A
     * group with no rules in it, negated or not, is neutral: it lets nothing in or out by itself.
     */
    public static boolean accepts(Condition condition, Function<String, Value> values, LocalDate today) {
        return switch (condition) {
            case Group group -> {
                if (isEmpty(group)) {
                    yield true;
                }
                boolean result = group.join() == Join.ALL;
                for (Condition inner : group.conditions()) {
                    if (isEmpty(inner)) {
                        continue;
                    }
                    boolean passes = accepts(inner, values, today);
                    if (group.join() == Join.ALL && !passes) {
                        result = false;
                        break;
                    }
                    if (group.join() == Join.ANY && passes) {
                        result = true;
                        break;
                    }
                }
                yield group.negated() != result;
            }
            case Rule rule -> holds(rule, values.apply(rule.field()), today);
        };
    }

    /** Whether the condition has no rule, in any of its groups: it lets everything through. */
    public static boolean isEmpty(Condition condition) {
        return ruleCount(condition) == 0;
    }

    /** How many rules it has, in all its groups. */
    public static int ruleCount(Condition condition) {
        return switch (condition) {
            case Group group -> group.conditions().stream().mapToInt(Filter::ruleCount).sum();
            case Rule rule -> 1;
        };
    }

    private static boolean holds(Rule rule, Value value, LocalDate today) {
        boolean empty = value == null || isBlank(value);
        if (rule.operator() == Operator.EMPTY) {
            return empty;
        }
        if (rule.operator() == Operator.NOT_EMPTY) {
            return !empty;
        }
        // A rule about a property the thing lacks leaves it out (2.3.1), unless it asks for "está vazia".
        if (empty) {
            return false;
        }
        List<String> wanted = rule.values();
        return switch (value) {
            case Choice choice -> switch (rule.operator()) {
                case IS -> !wanted.isEmpty() && choice.ids().contains(wanted.getFirst());
                case IS_NOT -> wanted.isEmpty() || !choice.ids().contains(wanted.getFirst());
                case ANY_OF -> intersects(choice.ids(), wanted);
                case NONE_OF -> !intersects(choice.ids(), wanted);
                default -> false;
            };
            case Text text -> {
                String have = Fold.plain(text.text());
                String want = wanted.isEmpty() ? "" : Fold.plain(wanted.getFirst());
                yield switch (rule.operator()) {
                    case CONTAINS -> have.contains(want);
                    case NOT_CONTAINS -> !have.contains(want);
                    case STARTS_WITH -> have.startsWith(want);
                    case IS -> have.equals(want);
                    default -> false;
                };
            }
            case Number number -> {
                Double first = number(wanted, 0);
                Double second = number(wanted, 1);
                double have = number.number();
                yield switch (rule.operator()) {
                    case EQUALS -> first != null && Math.abs(have - first) < 1e-9;
                    case GREATER -> first != null && have > first;
                    case LESS -> first != null && have < first;
                    case BETWEEN -> first != null && second != null
                            && have >= Math.min(first, second) && have <= Math.max(first, second);
                    default -> false;
                };
            }
            case Dates dates -> dates.days().stream().anyMatch(day -> dateHolds(rule, day, today));
        };
    }

    private static boolean dateHolds(Rule rule, LocalDate day, LocalDate today) {
        List<String> wanted = rule.values();
        return switch (rule.operator()) {
            case BEFORE -> day(wanted, 0) != null && day.isBefore(day(wanted, 0));
            case AFTER -> day(wanted, 0) != null && day.isAfter(day(wanted, 0));
            case BETWEEN -> {
                LocalDate from = day(wanted, 0);
                LocalDate to = day(wanted, 1);
                if (from == null || to == null) {
                    yield false;
                }
                if (to.isBefore(from)) {
                    LocalDate swap = from;
                    from = to;
                    to = swap;
                }
                yield !day.isBefore(from) && !day.isAfter(to);
            }
            case NEXT_DAYS -> {
                Double days = number(wanted, 0);
                // Counted from today, so that a huge number is every day ahead, not a date out of range.
                yield days != null && !day.isBefore(today) && ChronoUnit.DAYS.between(today, day) <= days;
            }
            default -> false;
        };
    }

    private static boolean isBlank(Value value) {
        return switch (value) {
            case Choice choice -> choice.ids().isEmpty();
            case Text text -> text.text() == null || text.text().isBlank();
            case Number number -> false;
            case Dates dates -> dates.days().isEmpty();
        };
    }

    private static boolean intersects(Collection<String> have, List<String> wanted) {
        return wanted.stream().anyMatch(have::contains);
    }

    private static Double number(List<String> values, int index) {
        if (values.size() <= index) {
            return null;
        }
        try {
            return Double.parseDouble(values.get(index).strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDate day(List<String> values, int index) {
        if (values.size() <= index) {
            return null;
        }
        try {
            return LocalDate.parse(values.get(index).strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Reads a condition back from the track's file; what it cannot read becomes an empty group. */
    public static Condition fromData(Object data) {
        if (!(data instanceof Map<?, ?> map)) {
            return Group.EMPTY;
        }
        if (map.containsKey("field")) {
            Operator operator;
            try {
                operator = Operator.valueOf(String.valueOf(map.get("op")));
            } catch (IllegalArgumentException unknown) {
                return Group.EMPTY;
            }
            List<String> values = new ArrayList<>();
            if (map.get("values") instanceof List<?> list) {
                list.forEach(v -> values.add(String.valueOf(v)));
            }
            return new Rule(String.valueOf(map.get("field")), operator, values);
        }
        Join join = "ANY".equals(map.get("join")) ? Join.ANY : Join.ALL;
        List<Condition> conditions = new ArrayList<>();
        if (map.get("rules") instanceof List<?> list) {
            for (Object item : list) {
                Condition read = fromData(item);
                if (!(read instanceof Group group && group.equals(Group.EMPTY) && item instanceof Map<?, ?> m
                        && m.containsKey("field"))) {
                    conditions.add(read);
                }
            }
        }
        return new Group(join, Boolean.TRUE.equals(map.get("not")), conditions);
    }

    /** The root of a filter as read from data: always a group. */
    public static Group rootFromData(Object data) {
        return fromData(data) instanceof Group group ? group : new Group(Join.ALL, false, List.of(fromData(data)));
    }
}

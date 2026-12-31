package io.github.luanfrombrazil.kvasir.update;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A version as the tags of the Releases write it (v0.2, v1.10, v0.1-alpha) and as the launcher
 * gives it to the app (0.2, 0.1-alpha): numbers apart, so 0.10 comes after 0.9; a missing number
 * counts as 0. A label after the dash marks a pre-release, which comes before the version without
 * it (0.1-alpha before 0.1), and labels compare part by part as in Semantic Versioning.
 */
public record Version(List<Integer> numbers, String label) implements Comparable<Version> {

    public Version {
        numbers = List.copyOf(numbers);
    }

    /** The version of "v1.2", "1.2" or "0.1-alpha"; empty when it is not one. */
    public static Optional<Version> of(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String plain = text.strip();
        if (plain.startsWith("v") || plain.startsWith("V")) {
            plain = plain.substring(1);
        }
        String label = "";
        int dash = plain.indexOf('-');
        if (dash >= 0) {
            label = plain.substring(dash + 1);
            plain = plain.substring(0, dash);
            if (!label.matches("[0-9A-Za-z-]+(\\.[0-9A-Za-z-]+)*")) {
                return Optional.empty();
            }
        }
        if (!plain.matches("\\d{1,9}(\\.\\d{1,9})*")) {
            return Optional.empty();
        }
        List<Integer> numbers = new ArrayList<>();
        for (String part : plain.split("\\.")) {
            numbers.add(Integer.parseInt(part));
        }
        return Optional.of(new Version(numbers, label));
    }

    /** Whether it is a pre-release, such as 0.1-alpha. */
    public boolean preRelease() {
        return !label.isEmpty();
    }

    @Override
    public int compareTo(Version other) {
        for (int i = 0; i < Math.max(numbers.size(), other.numbers.size()); i++) {
            int compared = Integer.compare(number(i), other.number(i));
            if (compared != 0) {
                return compared;
            }
        }
        if (preRelease() != other.preRelease()) {
            return preRelease() ? -1 : 1;
        }
        return compareLabels(label.split("\\."), other.label.split("\\."));
    }

    private static int compareLabels(String[] one, String[] other) {
        for (int i = 0; i < Math.min(one.length, other.length); i++) {
            boolean number = one[i].matches("\\d{1,18}");
            boolean otherNumber = other[i].matches("\\d{1,18}");
            int compared = number && otherNumber ? Long.compare(Long.parseLong(one[i]), Long.parseLong(other[i]))
                    : number != otherNumber ? (number ? -1 : 1)
                    : one[i].compareTo(other[i]);
            if (compared != 0) {
                return compared;
            }
        }
        return Integer.compare(one.length, other.length);
    }

    private int number(int i) {
        return i < numbers.size() ? numbers.get(i) : 0;
    }

    public boolean isNewerThan(Version other) {
        return compareTo(other) > 0;
    }

    @Override
    public String toString() {
        String numbered = String.join(".", numbers.stream().map(String::valueOf).toList());
        return preRelease() ? numbered + "-" + label : numbered;
    }
}

package io.github.luanfrombrazil.kvasir.update;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A version as the tags of the Releases write it (v0.2, v1.10) and as the installers give it to
 * the app (0.2): numbers apart, so 0.10 comes after 0.9; a missing number counts as 0.
 */
public record Version(List<Integer> numbers) implements Comparable<Version> {

    public Version {
        numbers = List.copyOf(numbers);
    }

    /** The version of "v1.2", "1.2" or "1.2.0-SNAPSHOT"; empty when it is not one. */
    public static Optional<Version> of(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String plain = text.strip();
        if (plain.startsWith("v") || plain.startsWith("V")) {
            plain = plain.substring(1);
        }
        int suffix = plain.indexOf('-');
        if (suffix >= 0) {
            plain = plain.substring(0, suffix);
        }
        if (!plain.matches("\\d{1,9}(\\.\\d{1,9})*")) {
            return Optional.empty();
        }
        List<Integer> numbers = new ArrayList<>();
        for (String part : plain.split("\\.")) {
            numbers.add(Integer.parseInt(part));
        }
        return Optional.of(new Version(numbers));
    }

    @Override
    public int compareTo(Version other) {
        for (int i = 0; i < Math.max(numbers.size(), other.numbers.size()); i++) {
            int compared = Integer.compare(number(i), other.number(i));
            if (compared != 0) {
                return compared;
            }
        }
        return 0;
    }

    private int number(int i) {
        return i < numbers.size() ? numbers.get(i) : 0;
    }

    public boolean isNewerThan(Version other) {
        return compareTo(other) > 0;
    }

    @Override
    public String toString() {
        return String.join(".", numbers.stream().map(String::valueOf).toList());
    }
}

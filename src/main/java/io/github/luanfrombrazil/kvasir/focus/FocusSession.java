package io.github.luanfrombrazil.kvasir.focus;

import io.github.luanfrombrazil.kvasir.focus.FocusSettings.Block;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A session under way: its blocks and how much of them has passed. It belongs to no card and no track. */
public final class FocusSession {

    /** A longer silence means the computer slept, and that time was neither focus nor break. */
    private static final Duration SLEPT = Duration.ofMinutes(2);

    private final FocusSettings settings;
    private final List<Block> blocks;
    private final LocalDateTime start;
    private LocalDateTime last;
    private int index;
    private Duration inBlock = Duration.ZERO;
    private boolean running = true;

    public FocusSession(FocusSettings settings, LocalDateTime now) {
        this.settings = settings;
        this.blocks = settings.blocks();
        this.start = now;
        this.last = now;
    }

    /** Lets the time pass. Returns whether the block changed, or the session ended. */
    public boolean tick(LocalDateTime now) {
        Duration passed = Duration.between(last, now);
        last = now;
        if (!running || over() || passed.isNegative() || passed.compareTo(SLEPT) > 0) {
            return false;
        }
        inBlock = inBlock.plus(passed);
        boolean changed = false;
        while (!over() && inBlock.compareTo(length()) >= 0) {
            inBlock = inBlock.minus(length());
            index++;
            changed = true;
            if (!over() && !(block().focus() ? settings.autoFocus() : settings.autoBreaks())) {
                inBlock = Duration.ZERO;
                running = false;
                break;
            }
        }
        return changed;
    }

    private Duration length() {
        return Duration.ofMinutes(block().minutes());
    }

    public boolean over() {
        return index >= blocks.size();
    }

    public Block block() {
        return blocks.get(index);
    }

    public List<Block> blocks() {
        return blocks;
    }

    public boolean running() {
        return running && !over();
    }

    /** A focus block is going on: the notices wait for the break. */
    public boolean focusing() {
        return running() && block().focus();
    }

    /** The block was reached and waits for the user to start it. */
    public boolean waiting() {
        return !running && !over() && inBlock.isZero();
    }

    public void pause() {
        running = false;
    }

    public void resume(LocalDateTime now) {
        last = now;
        running = true;
    }

    public Duration left() {
        return over() ? Duration.ZERO : length().minus(inBlock);
    }

    /** How much of the block has passed, from 0 to 1. */
    public double progress() {
        return over() ? 1 : (double) inBlock.toMillis() / length().toMillis();
    }

    /** The minutes of the whole session that have passed. */
    public double elapsedMinutes() {
        // Ended, the clock stays at the length of the session, however long it ran past it.
        if (over()) {
            return blocks.stream().mapToInt(Block::minutes).sum();
        }
        return blocks.stream().limit(index).mapToInt(Block::minutes).sum()
                + Math.min(inBlock.toMillis(), length().toMillis()) / 60_000.0;
    }

    /** "Foco 2 de 4", or the name of the break. */
    public String title() {
        if (over()) {
            return "";
        }
        return switch (block().kind()) {
            case FOCUS -> "Foco " + (blocks.stream().limit(index).filter(Block::focus).count() + 1) + " de "
                    + blocks.stream().filter(Block::focus).count();
            case SHORT_BREAK -> "Pausa curta";
            case LONG_BREAK -> "Pausa longa";
        };
    }

    /** What was done: each block with the whole minutes it took. */
    private List<Block> done() {
        List<Block> done = new ArrayList<>(blocks.subList(0, index));
        if (!over() && inBlock.toMinutes() > 0) {
            done.add(new Block(block().kind(), (int) inBlock.toMinutes()));
        }
        return done;
    }

    /** Less than a minute is not worth keeping. */
    public boolean worthKeeping() {
        return !done().isEmpty();
    }

    /** "1h 55min · 4 focos · 3 pausas" */
    public String summary() {
        List<Block> done = done();
        int minutes = done.stream().mapToInt(Block::minutes).sum();
        long focus = done.stream().filter(Block::focus).count();
        long breaks = done.size() - focus;
        String time = minutes < 60 ? minutes + "min"
                : minutes / 60 + "h" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + "min");
        return time + " · " + focus + (focus == 1 ? " foco" : " focos")
                + (breaks == 0 ? "" : " · " + breaks + (breaks == 1 ? " pausa" : " pausas"));
    }

    /** The session as it is stored, without answers yet. */
    public Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("start", start.truncatedTo(ChronoUnit.SECONDS).toString());
        data.put("end", last.truncatedTo(ChronoUnit.SECONDS).toString());
        data.put("planned", blocks.stream().mapToInt(Block::minutes).sum());
        data.put("blocks", done().stream()
                .map(b -> Map.<String, Object>of("kind", b.kind().name(), "minutes", b.minutes())).toList());
        return data;
    }

    public LocalDateTime start() {
        return start;
    }
}

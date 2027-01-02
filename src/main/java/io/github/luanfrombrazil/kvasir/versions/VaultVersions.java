package io.github.luanfrombrazil.kvasir.versions;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The versions of the vault with git (D-87, 2.7): the vault is a repository, each track's folder
 * a repository of its own linked to it as a submodule, and the Biblioteca and the cache stay out.
 * The screen speaks without git's words: changed cards, news to bring, only on this computer.
 * Everything here runs git, so it is called away from the screen.
 */
public final class VaultVersions {

    /** The branch of every repository the app starts. */
    static final String BRANCH = "main";
    private static final String APP_FOLDER = ".kvasir";
    /** What never goes to git: the books, the cache, the copies of before a migration, the lock. */
    static final List<String> IGNORED = List.of("library/", "cache/", "migrated-v1/", "lock", "library-cache.yaml", "author/");

    /** A track as the versions see it: its id, its name and its folder in the vault. */
    public record Line(String id, String name, Path folder, Map<String, String> notes) {
        /**
         * @param notes the note of each card, as a path inside the track's folder, to count a
         *              changed note as its card
         */
        public Line {
            notes = Map.copyOf(notes);
        }
    }

    /**
     * How a repository is.
     *
     * @param cards   cards with changes not saved as a version yet
     * @param files   other files with such changes
     * @param ahead   versions saved here and not sent
     * @param behind  versions there and not brought here
     * @param remote  whether it has a place to send to
     * @param problem a reason when git could not say, or null
     */
    public record Status(int cards, int files, int ahead, int behind, boolean remote, String problem,
                         List<FileChange> unsaved, List<FileChange> toSend, List<FileChange> incoming) {

        public Status {
            unsaved = List.copyOf(unsaved);
            toSend = List.copyOf(toSend);
            incoming = List.copyOf(incoming);
        }

        public Status(int cards, int files, int ahead, int behind, boolean remote, String problem) {
            this(cards, files, ahead, behind, remote, problem, List.of(), List.of(), List.of());
        }

        /** Whether there is a list of files to show under the row. */
        public boolean detailed() {
            return !unsaved.isEmpty() || !toSend.isEmpty() || !incoming.isEmpty();
        }

        public boolean changed() {
            return cards + files > 0;
        }

        /** The words of the row, as in the screens: "5 cards alterados", "3 novidades"... */
        public String text() {
            if (problem != null) {
                return problem;
            }
            List<String> parts = new ArrayList<>();
            if (cards > 0) {
                parts.add(cards + (cards == 1 ? " card alterado" : " cards alterados"));
            }
            if (files > 0) {
                parts.add(files + (files == 1 ? " arquivo alterado" : " arquivos alterados"));
            }
            if (behind > 0) {
                parts.add(behind + (behind == 1 ? " novidade" : " novidades"));
            }
            if (ahead > 0 && remote) {
                parts.add(ahead + (ahead == 1 ? " versão para enviar" : " versões para enviar"));
            }
            if (!remote) {
                parts.add("Só neste computador");
            }
            return parts.isEmpty() ? "Sincronizado" : String.join(" · ", parts);
        }

        /** The one thing to do now, the button of the row. */
        public Action action() {
            if (problem != null) {
                return Action.NONE;
            }
            if (changed()) {
                return Action.SAVE;
            }
            if (behind > 0) {
                return Action.DOWNLOAD;
            }
            if (!remote) {
                return Action.PUBLISH;
            }
            return ahead > 0 ? Action.SEND : Action.NONE;
        }
    }

    /** What happened to a file, in the words of the screen. */
    public enum Change {
        NEW("Novo"), CHANGED("Alterado"), DELETED("Apagado"), RENAMED("Renomeado");

        private final String label;

        Change(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * One file of a change: its path in the track (or the vault), what happened to it, and the
     * card it belongs to (its note or its .properties/cards file), or null.
     *
     * @param before the old path of a renamed file, else null
     */
    public record FileChange(String path, Change change, String cardId, String before) {
    }

    public enum Action {
        SAVE("Salvar versão"), DOWNLOAD("Baixar"), SEND("Enviar"), PUBLISH("Publicar"), NONE("");

        private final String label;

        Action(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final Path root;
    private final Supplier<String> token;
    private final Supplier<String> author;

    /**
     * @param token  the GitHub token of Configurações, read at each use
     * @param author the name for the versions when git has none configured
     */
    public VaultVersions(Path root, Supplier<String> token, Supplier<String> author) {
        this.root = root;
        this.token = token;
        this.author = author;
    }

    public Path root() {
        return root;
    }

    /** Whether the vault is a repository already. */
    public boolean started() {
        return Files.exists(root.resolve(".git"));
    }

    Git git(Path folder) {
        return new Git(folder, token.get());
    }

    /**
     * Makes the vault a repository with each track as a submodule, and saves the first version of
     * all of them. Tracks that are already repositories, as a cloned one, keep their history.
     */
    public void start(List<Line> lines) throws IOException {
        Git git = git(root);
        if (!started()) {
            init(git);
        }
        ignore();
        upgradeAuthorMarks(lines);
        for (Line line : lines) {
            attach(line);
        }
        git.check("add", "-A");
        if (hasStaged(git)) {
            commit(git, "Primeira versão do acervo");
        }
    }

    /** Tracks made or brought in after the start become repositories and submodules too. */
    public void attachNew(List<Line> lines) throws IOException {
        if (!started()) {
            return;
        }
        ignore();
        upgradeAuthorMarks(lines);
        for (Line line : lines) {
            if (!registered(line.folder())) {
                attach(line);
                if (registered(line.folder())) {
                    commit(git(root), "Nova trilha: " + line.name(), false, ".gitmodules", name(line.folder()));
                }
            }
        }
    }

    private void init(Git git) throws IOException {
        git.check("init", "-q");
        git.run("symbolic-ref", "HEAD", "refs/heads/" + BRANCH);
    }

    /** The lines of .kvasir/.gitignore that keep the books and the cache out. */
    void ignore() throws IOException {
        Path file = root.resolve(APP_FOLDER).resolve(".gitignore");
        Files.createDirectories(file.getParent());
        List<String> lines = Files.exists(file) ? new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8))
                : new ArrayList<>();
        Set<String> present = new HashSet<>();
        lines.forEach(line -> present.add(line.strip()));
        boolean added = false;
        for (String rule : IGNORED) {
            if (!present.contains(rule) && !present.contains(rule.replaceFirst("/$", ""))) {
                lines.add(rule);
                added = true;
            }
        }
        if (added) {
            Files.write(file, lines, StandardCharsets.UTF_8);
        }
    }

    /** The track's folder as a repository with its first version, linked to the vault's. */
    private void attach(Line line) throws IOException {
        Path folder = line.folder();
        if (!Files.isDirectory(folder)) {
            return;
        }
        Git track = git(folder);
        if (!Files.exists(folder.resolve(".git"))) {
            init(track);
        }
        track.check("add", "-A");
        if (hasStaged(track) || !hasCommits(track)) {
            commit(track, "Primeira versão de " + line.name(), true);
        }
        if (registered(folder)) {
            return;
        }
        // An imported track not published yet is found by a clone of the vault at its author's.
        String own = remoteUrl(track);
        String url = own != null ? own : remoteUrl(track, AUTHOR);
        Git vault = git(root);
        Git.Result added = vault.run("submodule", "add", "-q", "--force", url == null ? "./" + name(folder) : url, name(folder));
        if (!added.ok()) {
            throw new IOException("Não foi possível ligar a trilha " + line.name() + ": " + added.lastLine());
        }
    }

    /** Whether the vault's repository knows the folder as a submodule. */
    boolean registered(Path folder) throws IOException {
        Git.Result found = git(root).run("ls-files", "--stage", "--", name(folder));
        return found.ok() && found.output().startsWith("160000");
    }

    private String name(Path folder) {
        return root.relativize(folder).toString().replace('\\', '/');
    }

    /** The state of the vault's own files (settings, the inbox): the tracks are their own rows. */
    public Status vaultStatus(boolean fetch) {
        return status(root, Map.of(), true, fetch);
    }

    public Status status(Line line, boolean fetch) {
        if (!Files.exists(line.folder().resolve(".git"))) {
            return new Status(0, 0, 0, 0, false, "Ainda sem versões");
        }
        Status status = status(line.folder(), line.notes(), false, fetch);
        if (status.problem() != null) {
            return status;
        }
        try {
            String ref = authorRef(line.folder());
            if (ref == null) {
                return status;
            }
            // A track of another person: what Baixar brings is the user's own news and the author's.
            Git git = git(line.folder());
            int news = authorNews(git, ref, fetch);
            if (news == 0) {
                return status;
            }
            List<FileChange> incoming = new ArrayList<>(status.incoming());
            incoming.addAll(between(git, "HEAD", ref, line.notes(), false));
            return new Status(status.cards(), status.files(), status.ahead(), status.behind() + news, status.remote(),
                    null, status.unsaved(), status.toSend(), incoming);
        } catch (IOException e) {
            return status;
        }
    }

    private Status status(Path folder, Map<String, String> notes, boolean vault, boolean fetch) {
        Git git = git(folder);
        try {
            Git.Result changes = vault
                    ? git.run("status", "--porcelain=v1", "-uall", "--ignore-submodules=all")
                    : git.run("status", "--porcelain=v1", "-uall");
            if (!changes.ok()) {
                return new Status(0, 0, 0, 0, false, "Não foi possível ler: " + changes.lastLine());
            }
            Set<String> cards = new HashSet<>();
            int files = 0;
            List<FileChange> unsaved = porcelain(changes.output(), notes);
            for (FileChange change : unsaved) {
                if (change.cardId() != null) {
                    cards.add(change.cardId());
                } else {
                    files++;
                }
            }
            boolean remote = remoteUrl(git) != null;
            if (remote && fetch) {
                git.run("fetch", "-q", "origin");
            }
            int ahead = 0;
            int behind = 0;
            if (remote && hasUpstream(git)) {
                ahead = count(git, "@{u}..HEAD");
                behind = count(git, "HEAD..@{u}");
            } else if (remote) {
                // Never sent: everything here is still to be sent.
                ahead = hasCommits(git) ? Math.max(1, count(git, "HEAD")) : 0;
                remote = false;
            }
            List<FileChange> toSend = remote && ahead > 0 ? between(git, "@{u}", "HEAD", notes, vault) : List.of();
            List<FileChange> incoming = remote && behind > 0 ? between(git, "HEAD", "@{u}", notes, vault) : List.of();
            return new Status(cards.size(), files, ahead, behind, remote, null, unsaved, toSend, incoming);
        } catch (IOException e) {
            return new Status(0, 0, 0, 0, false, e.getMessage());
        }
    }

    /** The lines of git status --porcelain=v1, one file each. */
    static List<FileChange> porcelain(String output, Map<String, String> notes) {
        List<FileChange> found = new ArrayList<>();
        for (String line : output.split("\n")) {
            if (line.length() < 4) {
                continue;
            }
            String code = line.substring(0, 2);
            String path = line.substring(3);
            String before = null;
            int arrow = path.indexOf(" -> ");
            if (arrow >= 0) {
                before = unquote(path.substring(0, arrow));
                path = path.substring(arrow + 4);
            }
            path = unquote(path);
            Change change = code.equals("??") || code.indexOf('A') >= 0 ? Change.NEW
                    : code.indexOf('D') >= 0 ? Change.DELETED
                    : code.indexOf('R') >= 0 ? Change.RENAMED : Change.CHANGED;
            found.add(new FileChange(path, change, cardOf(path, notes), change == Change.RENAMED ? before : null));
        }
        return found;
    }

    /** The files that differ between two versions, as git diff --name-status gives them. */
    private static List<FileChange> between(Git git, String from, String to, Map<String, String> notes, boolean vault)
            throws IOException {
        Git.Result result = vault
                ? git.run("diff", "--name-status", "-M", "--ignore-submodules=all", from, to)
                : git.run("diff", "--name-status", "-M", from, to);
        return result.ok() ? nameStatus(result.output(), notes) : List.of();
    }

    static List<FileChange> nameStatus(String output, Map<String, String> notes) {
        List<FileChange> found = new ArrayList<>();
        for (String line : output.split("\n")) {
            String[] parts = line.split("\t");
            if (parts.length < 2 || parts[0].isEmpty()) {
                continue;
            }
            char code = parts[0].charAt(0);
            String path = unquote(parts[parts.length - 1]);
            Change change = switch (code) {
                case 'A' -> Change.NEW;
                case 'D' -> Change.DELETED;
                case 'R' -> Change.RENAMED;
                default -> Change.CHANGED;
            };
            found.add(new FileChange(path, change, cardOf(path, notes),
                    change == Change.RENAMED && parts.length > 2 ? unquote(parts[1]) : null));
        }
        return found;
    }

    private static String unquote(String path) {
        return path.length() > 1 && path.startsWith("\"") && path.endsWith("\"") ? path.substring(1, path.length() - 1) : path;
    }

    /** The card of a changed file: its .properties/cards/<id>.yaml, or its note. */
    static String cardOf(String path, Map<String, String> notes) {
        String prefix = ".properties/cards/";
        if (path.startsWith(prefix) && path.endsWith(".yaml")) {
            return path.substring(prefix.length(), path.length() - ".yaml".length());
        }
        return notes.get(path);
    }

    /** Whether the branch follows one of its remote, the one Baixar and Enviar use. */
    private static boolean hasUpstream(Git git) throws IOException {
        return git.run("rev-parse", "-q", "--verify", "@{u}").ok();
    }

    private static int count(Git git, String range) throws IOException {
        Git.Result result = git.run("rev-list", "--count", range);
        try {
            return result.ok() ? Integer.parseInt(result.output().strip()) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Salvar versão: every change of the track becomes a version, and the vault points at it. */
    public void save(Line line) throws IOException {
        Git track = git(line.folder());
        onBranch(track);
        track.check("add", "-A");
        if (hasStaged(track)) {
            commit(track, message(line.name(), status(line, false)));
        }
        pointAt(line);
    }

    /** Salvar versão of the Acervo geral: the vault's own files and where each track is. */
    public void saveVault() throws IOException {
        Git git = git(root);
        onBranch(git);
        forgetGoneTracks();
        git.check("add", "-A");
        if (hasStaged(git)) {
            commit(git, message("Acervo geral", vaultStatus(false)));
        }
    }

    /**
     * The link the vault keeps for the track (.gitmodules) is the track's own remote once it has
     * one: a ./name, kept from before it had one, only works where the vault's remote has it beside.
     */
    private void followRemote(Git vault, Path folder) throws IOException {
        String url = remoteUrl(git(folder));
        String key = submoduleKey(name(folder));
        if (url == null || key == null) {
            return;
        }
        Git.Result kept = vault.run("config", "-f", ".gitmodules", "--get", key + ".url");
        if (!kept.ok() || !kept.output().strip().equals(url)) {
            vault.check("config", "-f", ".gitmodules", key + ".url", url);
            vault.run("submodule", "sync", "-q", "--", name(folder));
            vault.check("add", "--", ".gitmodules");
        }
    }

    /** The vault's repository moves to the track's last version, so a clone of it finds the track as it is. */
    private void pointAt(Line line) throws IOException {
        if (!started() || !registered(line.folder())) {
            return;
        }
        Git vault = git(root);
        followRemote(vault, line.folder());
        vault.check("add", "--", name(line.folder()));
        Git.Result staged = vault.run("diff", "--cached", "--quiet", "--", name(line.folder()), ".gitmodules");
        if (!staged.ok()) {
            vault.run("add", "--", ".gitmodules");
            commit(vault, "Nova versão de " + line.name(), false, ".gitmodules", name(line.folder()));
        }
    }

    /** A track deleted in the app leaves the vault's repository too. */
    private void forgetGoneTracks() throws IOException {
        Git git = git(root);
        Git.Result paths = git.run("config", "-f", ".gitmodules", "--get-regexp", "^submodule\\..*\\.path$");
        if (!paths.ok()) {
            return;
        }
        for (String row : paths.output().split("\n")) {
            int space = row.indexOf(' ');
            if (space < 0) {
                continue;
            }
            String key = row.substring(0, space);
            String path = row.substring(space + 1).strip();
            if (!Files.exists(root.resolve(path))) {
                git.run("rm", "-q", "--cached", "--", path);
                git.run("config", "-f", ".gitmodules", "--remove-section", key.substring(0, key.length() - ".path".length()));
            }
        }
    }

    // Versions of a line, and going back to one (G-2)

    /** One version of a line: its id, when and by whom it was saved, and what it says. */
    public record Version(String id, String when, String author, String message) {
    }

    /** The versions of a repository, the newest first. */
    public List<Version> history(Path folder, int max) throws IOException {
        Git git = git(folder);
        if (!hasCommits(git)) {
            return List.of();
        }
        String output = git.check("log", "-n", Integer.toString(max), "--date=format:%d/%m/%Y %H:%M",
                "--format=%H%x1f%ad%x1f%an%x1f%s");
        List<Version> versions = new ArrayList<>();
        for (String row : output.split("\n")) {
            String[] parts = row.split("\u001f", -1);
            if (parts.length == 4) {
                versions.add(new Version(parts[0], parts[1], parts[2], parts[3]));
            }
        }
        return versions;
    }

    /**
     * Voltar a esta versão: the files of the track become those of that version, saved as a new
     * version, so nothing of the history is lost and going back can be undone the same way.
     */
    public void restore(Line line, Version version) throws IOException {
        Git git = git(line.folder());
        onBranch(git);
        if (status(line, false).changed()) {
            throw new IOException("Salve uma versão antes de voltar a outra");
        }
        git.check("read-tree", "-u", "--reset", version.id());
        if (hasStaged(git)) {
            commit(git, "Volta à versão de " + version.when());
        }
        pointAt(line);
    }

    // Conflicts (G-1)

    /** Which of the two a conflict keeps: the version of this computer, or the one from there. */
    public enum Side { MINE, THEIRS }

    /**
     * A card (or another file) changed here and there in the same points: its files, by path.
     *
     * @param cardId the card, or null for another file
     * @param name   what the screen calls it: the card's title, or the file's name
     */
    public record Conflict(String key, String cardId, String name, List<String> paths) {
        public Conflict {
            paths = List.copyOf(paths);
        }
    }

    /** Baixar found conflicts: nothing changed, and these wait for the user's choice. */
    public static final class ConflictsFound extends IOException {
        private final List<Conflict> conflicts;

        ConflictsFound(List<Conflict> conflicts) {
            super(conflicts.size() == 1 ? "1 card em conflito" : conflicts.size() + " cards em conflito");
            this.conflicts = List.copyOf(conflicts);
        }

        public List<Conflict> conflicts() {
            return conflicts;
        }
    }

    /** One file of a conflict as each side has it; null where that side deleted it. */
    public record Sides(String path, String mine, String theirs) {
    }

    /** The two versions of the files of a conflict, for Lado a lado. */
    public List<Sides> sides(Line line, Conflict conflict) throws IOException {
        Git git = git(line.folder());
        List<Sides> sides = new ArrayList<>();
        for (String path : conflict.paths()) {
            sides.add(new Sides(path, show(git, "HEAD", path), show(git, "@{u}", path)));
        }
        return sides;
    }

    private static String show(Git git, String version, String path) throws IOException {
        Git.Result shown = git.run("show", version + ":" + path);
        return shown.ok() ? shown.output() : null;
    }

    /**
     * Joins the versions of there with these, each conflict as the user chose: every conflict must
     * have a side. Saved as one version.
     */
    public void resolve(Line line, Map<String, Side> choices, List<Conflict> conflicts) throws IOException {
        for (Conflict conflict : conflicts) {
            if (!choices.containsKey(conflict.key())) {
                throw new IOException("Escolha uma versão para " + conflict.name());
            }
        }
        Git git = git(line.folder());
        onBranch(git);
        Git.Result merging = git.run("merge", "-q", "--no-commit", "--no-ff", "@{u}");
        if (!merging.ok() && !Files.exists(gitDir(line.folder()).resolve("MERGE_HEAD"))) {
            // Not even started (git refused it): nothing to take or commit.
            throw new IOException(explained("Não foi possível juntar as novidades do autor", merging));
        }
        try {
            for (Conflict conflict : conflicts) {
                Side side = choices.get(conflict.key());
                for (String path : conflict.paths()) {
                    take(git, line.folder(), path, side == Side.MINE ? "HEAD" : "MERGE_HEAD");
                }
            }
            if (!git.run("diff", "--name-only", "--diff-filter=U").output().isBlank()) {
                throw new IOException("Ainda há pontos em conflito");
            }
            git.check("add", "-A");
            commit(git, "Junta as versões de lá: " + conflicts.size()
                    + (conflicts.size() == 1 ? " conflito resolvido" : " conflitos resolvidos"));
        } catch (IOException e) {
            git.run("merge", "--abort");
            throw e;
        }
        pointAt(line);
    }

    /** The file as that version has it, or gone when that version has none. */
    private static void take(Git git, Path folder, String path, String version) throws IOException {
        if (git.run("cat-file", "-e", version + ":" + path).ok()) {
            git.check("checkout", version, "--", path);
        } else {
            git.run("rm", "-q", "-f", "--ignore-unmatch", "--", path);
            Files.deleteIfExists(folder.resolve(path));
        }
    }

    /** The conflicts of a join that stopped, by card: their files, named. */
    private static List<Conflict> conflicts(Git git, Map<String, String> notes, java.util.function.Function<String, String> titles)
            throws IOException {
        Map<String, List<String>> byKey = new LinkedHashMap<>();
        Map<String, String> cards = new LinkedHashMap<>();
        for (String path : git.run("diff", "--name-only", "--diff-filter=U").output().split("\n")) {
            String file = unquote(path.strip());
            if (file.isEmpty()) {
                continue;
            }
            String card = cardOf(file, notes);
            String key = card != null ? card : file;
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(file);
            if (card != null) {
                cards.put(key, card);
            }
        }
        List<Conflict> found = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : byKey.entrySet()) {
            String card = cards.get(entry.getKey());
            String title = card == null ? null : titles.apply(card);
            String file = entry.getValue().getFirst();
            String name = title != null ? title : file.substring(file.lastIndexOf('/') + 1);
            found.add(new Conflict(entry.getKey(), card, name, entry.getValue()));
        }
        return found;
    }

    /**
     * Baixar of a track: as {@link #download(Path)}, but when the same card changed here and there
     * nothing changes and the conflicts come in {@link ConflictsFound}, to be chosen one by one. The
     * author's news of a track of another person come apart, with {@link #downloadFromAuthor}.
     *
     * @param titles the title of a card by its id, or null
     */
    public void download(Line line, java.util.function.Function<String, String> titles) throws IOException {
        Git git = git(line.folder());
        onBranch(git);
        if (!hasUpstream(git)) {
            // Only the author's news, or none: nothing of the user's own to bring.
            return;
        }
        deepen(git, line.folder());
        if (git.run("pull", "-q", "--no-rebase", "--ff-only").ok()) {
            return;
        }
        git.run("fetch", "-q", "origin");
        Git.Result joined = git.run("merge", "-q", "--no-edit", "@{u}");
        if (joined.ok()) {
            pointAt(line);
            return;
        }
        List<Conflict> found = conflicts(git, line.notes(), titles);
        git.run("merge", "--abort");
        if (found.isEmpty()) {
            throw new IOException(explained("Não foi possível juntar as versões", joined));
        }
        throw new ConflictsFound(found);
    }

    private static final String UNSAVED = "Há mudanças ainda não salvas numa versão. Salve uma versão e baixe de novo.";

    /** git refused because files changed here and not saved would be written over ("Aborting"). */
    private static boolean overwrites(Git.Result result) {
        String said = result.output();
        return said.contains("would be overwritten") || said.contains("Your local changes") || said.strip().endsWith("Aborting");
    }

    /** What git said, in words of the app where it is known; its last line otherwise. */
    private static String explained(String what, Git.Result result) {
        return overwrites(result) ? UNSAVED : what + ": " + result.lastLine();
    }

    // A track of another person (G-4)

    /**
     * The mark, in the track's own git config (never sent), of a track brought from another person:
     * the branch of the author's repository its news come from.
     */
    private static final String AUTHOR_KEY = "kvasir.author";

    /** The remote of the author's repository; origin is left for the user's own, where Publicar sends. */
    private static final String AUTHOR = "author";

    /**
     * Marks a track cloned from another person's repository: the link it came from becomes the
     * author's, where Baixar brings the author's news from, and the track has no repository of the
     * user's until Publicar.
     */
    public static void markFromAuthor(Path folder) throws IOException {
        Git git = new Git(folder, null);
        Git.Result tracked = git.run("rev-parse", "-q", "--abbrev-ref", "--symbolic-full-name", "@{u}");
        String upstream = tracked.ok() ? tracked.output().strip() : "";
        String branch = upstream.startsWith("origin/") ? upstream.substring("origin/".length()) : BRANCH;
        git.check("remote", "rename", "origin", AUTHOR);
        git.run("branch", "-q", "--unset-upstream");
        git.check("config", AUTHOR_KEY, "refs/remotes/" + AUTHOR + "/" + branch);
    }

    /**
     * The tracks marked by an older Kvasir ("true"), whose origin was the author's repository, get
     * their author's link apart, as {@link #markFromAuthor} does now.
     */
    private void upgradeAuthorMarks(List<Line> lines) throws IOException {
        for (Line line : lines) {
            if (Files.exists(line.folder().resolve(".git"))
                    && "true".equals(git(line.folder()).run("config", "--get", AUTHOR_KEY).output().strip())) {
                if (remoteUrl(git(line.folder())) == null) {
                    git(line.folder()).check("config", "--unset", AUTHOR_KEY);
                } else {
                    markFromAuthor(line.folder());
                }
            }
        }
    }

    public boolean fromAuthor(Path folder) throws IOException {
        return authorRef(folder) != null;
    }

    /** The author's branch a track of another person follows, or null for a track of the user's. */
    private String authorRef(Path folder) throws IOException {
        if (!Files.exists(folder.resolve(".git"))) {
            return null;
        }
        String ref = git(folder).run("config", "--get", AUTHOR_KEY).output().strip();
        return ref.startsWith("refs/") ? ref : null;
    }

    /** The author's versions not here yet; with fetch, asks the author's repository first. */
    private static int authorNews(Git git, String ref, boolean fetch) throws IOException {
        if (fetch) {
            git.run("fetch", "-q", AUTHOR);
        }
        return git.run("rev-parse", "-q", "--verify", ref).ok() ? count(git, "HEAD.." + ref) : 0;
    }

    /** Importar trilha clones only the last version: joining versions, or sending them, needs the rest. */
    private void deepen(Git git, Path folder) throws IOException {
        if (Files.exists(gitDir(folder).resolve("shallow"))) {
            git.run("fetch", "-q", "--unshallow", authorRef(folder) != null ? AUTHOR : "origin");
        }
    }

    /**
     * A suggestion of the author: a card the user changed and the author changed too, kept as the
     * user has it; its files as the author has them, null where the author deleted one.
     */
    public record Suggestion(String key, String cardId, String name, Map<String, String> files) {
        public Suggestion {
            files = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(files));
        }
    }

    /**
     * Baixar of a track of another person: what the user did not touch comes as the author has it;
     * a card the user changed stays as it is, and the author's version comes back as a suggestion.
     */
    public List<Suggestion> downloadFromAuthor(Line line, java.util.function.Function<String, String> titles) throws IOException {
        String ref = authorRef(line.folder());
        if (ref == null) {
            return List.of();
        }
        Git git = git(line.folder());
        onBranch(git);
        deepen(git, line.folder());
        git.check("fetch", "-q", AUTHOR);
        if (!git.run("rev-parse", "-q", "--verify", ref).ok()) {
            return List.of();
        }
        String base = git.check("merge-base", "HEAD", ref).strip();
        if (git.check("rev-parse", ref).strip().equals(base)) {
            return List.of();
        }
        // The author's news are joined by git with what is saved: what is not saved yet would be
        // mixed into that version, or lost if the join is undone.
        if (!git.check("status", "--porcelain").isBlank()) {
            throw new IOException(UNSAVED);
        }
        if (git.check("rev-parse", "HEAD").strip().equals(base)) {
            git.check("merge", "-q", "--ff-only", ref);
            pointAt(line);
            return List.of();
        }
        Set<String> mine = new HashSet<>();
        for (String path : git.check("diff", "--name-only", base, "HEAD").split("\n")) {
            String file = unquote(path.strip());
            if (!file.isEmpty()) {
                String card = cardOf(file, line.notes());
                mine.add(card != null ? card : file);
            }
        }
        Map<String, Map<String, String>> kept = new LinkedHashMap<>();
        Map<String, String> cardOfKey = new LinkedHashMap<>();
        for (String path : git.check("diff", "--name-only", base, ref).split("\n")) {
            String file = unquote(path.strip());
            if (file.isEmpty()) {
                continue;
            }
            String card = cardOf(file, line.notes());
            String key = card != null ? card : file;
            if (mine.contains(key)) {
                kept.computeIfAbsent(key, k -> new LinkedHashMap<>()).put(file, show(git, ref, file));
                if (card != null) {
                    cardOfKey.put(key, card);
                }
            }
        }
        Git.Result merging = git.run("merge", "-q", "--no-commit", "--no-ff", ref);
        if (!merging.ok() && !Files.exists(gitDir(line.folder()).resolve("MERGE_HEAD"))) {
            // Not even started (git refused it): nothing to take or commit.
            throw new IOException(explained("Não foi possível juntar as novidades do autor", merging));
        }
        try {
            for (Map<String, String> files : kept.values()) {
                for (String file : files.keySet()) {
                    take(git, line.folder(), file, "HEAD");
                }
            }
            if (!git.run("diff", "--name-only", "--diff-filter=U").output().isBlank()) {
                throw new IOException("Não foi possível juntar as novidades do autor");
            }
            git.check("add", "-A");
            commit(git, "Novidades do autor");
        } catch (IOException e) {
            git.run("merge", "--abort");
            throw e;
        }
        pointAt(line);
        List<Suggestion> suggestions = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> entry : kept.entrySet()) {
            String card = cardOfKey.get(entry.getKey());
            String title = card == null ? null : titles.apply(card);
            String file = entry.getValue().keySet().iterator().next();
            suggestions.add(new Suggestion(entry.getKey(), card, title != null ? title : file.substring(file.lastIndexOf('/') + 1),
                    entry.getValue()));
        }
        return suggestions;
    }

    /**
     * Baixar: brings the versions from there; when both sides changed, the two are joined. For the
     * vault, the tracks that came with the news are cloned; one that cannot come does not stop the
     * others.
     *
     * @return the folders of the tracks that could not come, for {@link #notBrought}
     */
    public List<String> download(Path folder) throws IOException {
        Git git = git(folder);
        onBranch(git);
        deepen(git, folder);
        Git.Result fast = git.run("pull", "-q", "--no-rebase", "--ff-only");
        if (!fast.ok()) {
            Git.Result joined = git.run("pull", "-q", "--no-rebase", "--no-edit");
            if (!joined.ok()) {
                git.run("merge", "--abort");
                throw new IOException(overwrites(joined) ? UNSAVED
                        : "As mudanças daqui e as de lá mexem nos mesmos pontos. Salve uma versão e tente de novo, "
                        + "ou resolva no git: " + joined.lastLine());
            }
        }
        List<String> missing = new ArrayList<>();
        if (folder.equals(root)) {
            // Tracks that came with the news are cloned into their folders.
            for (String path : submodulePaths()) {
                Path track = root.resolve(path);
                if (!Files.exists(track.resolve(".git"))) {
                    Git.Result cloned = git.run("submodule", "update", "--init", "--", path);
                    if (cloned.ok() && Files.exists(track.resolve(".git"))) {
                        onBranch(git(track));
                    } else {
                        missing.add(path);
                    }
                }
            }
        }
        return missing;
    }

    /** What to say of the tracks a Baixar could not bring: said, not hidden, or they would just not be there. */
    public static String notBrought(List<String> folders) {
        return "As novidades chegaram, mas não deu para trazer a trilha " + String.join(", ", folders)
                + ": o link dela no acervo não abre daqui. Publique a trilha na máquina de onde ela veio.";
    }

    /** Enviar: the versions saved here go there. */
    public void send(Path folder) throws IOException {
        Git git = git(folder);
        onBranch(git);
        deepen(git, folder);
        git.check("push", "-q", "-u", "origin", "HEAD");
    }

    /**
     * Publicar: the repository gets its place, an empty repository whose link the user gave or the
     * app made on GitHub, and everything goes there. A track's link goes into the vault's, so a
     * clone of the vault brings the track from there.
     */
    public void publish(Path folder, String url) throws IOException {
        String link = url.strip();
        if (link.isEmpty() || link.startsWith("-")) {
            throw new IOException("Link de repositório inválido");
        }
        Git git = git(folder);
        onBranch(git);
        deepen(git, folder);
        if (!hasCommits(git)) {
            git.check("add", "-A");
            commit(git, "Primeira versão", true);
        }
        if (remoteUrl(git) == null) {
            git.check("remote", "add", "origin", link);
        } else {
            git.check("remote", "set-url", "origin", link);
        }
        git.check("push", "-q", "-u", "origin", "HEAD");
        if (!folder.equals(root) && started() && registered(folder)) {
            Git vault = git(root);
            String key = submoduleKey(name(folder));
            if (key != null) {
                vault.check("config", "-f", ".gitmodules", key + ".url", link);
                vault.run("submodule", "sync", "-q", "--", name(folder));
                vault.check("add", "--", ".gitmodules");
                commit(vault, "Trilha publicada: " + name(folder), false, ".gitmodules");
            }
        }
    }

    private String submoduleKey(String path) throws IOException {
        Git.Result paths = git(root).run("config", "-f", ".gitmodules", "--get-regexp", "^submodule\\..*\\.path$");
        if (!paths.ok()) {
            return null;
        }
        for (String row : paths.output().split("\n")) {
            int space = row.indexOf(' ');
            if (space > 0 && row.substring(space + 1).strip().equals(path)) {
                String key = row.substring(0, space);
                return key.substring(0, key.length() - ".path".length());
            }
        }
        return null;
    }

    private List<String> submodulePaths() throws IOException {
        List<String> paths = new ArrayList<>();
        Git.Result found = git(root).run("config", "-f", ".gitmodules", "--get-regexp", "^submodule\\..*\\.path$");
        if (found.ok()) {
            for (String row : found.output().split("\n")) {
                int space = row.indexOf(' ');
                if (space > 0) {
                    paths.add(row.substring(space + 1).strip());
                }
            }
        }
        return paths;
    }

    /**
     * Sincronizar tudo: in the vault and in every track, saves what changed, brings what is there
     * and sends what is here. A track with no place to send to only saves. Gives what failed.
     */
    public Map<String, String> syncAll(List<Line> lines) {
        return syncAll(lines, id -> null, new Listener() {
        });
    }

    /** What Sincronizar tudo found on the way: conflicts to choose, and the suggestions of an author. */
    public interface Listener {
        default void conflicts(Line line, List<Conflict> conflicts) {
        }

        default void suggested(Line line, List<Suggestion> suggestions) {
        }
    }

    public Map<String, String> syncAll(List<Line> lines, java.util.function.Function<String, String> titles, Listener listener) {
        Map<String, String> failed = new LinkedHashMap<>();
        for (Line line : lines) {
            try {
                Status status = status(line, false);
                if (status.changed()) {
                    save(line);
                }
                syncLine(line, titles, listener);
            } catch (ConflictsFound e) {
                listener.conflicts(line, e.conflicts());
                failed.put(line.id(), line.name() + ": " + e.getMessage());
            } catch (IOException e) {
                failed.put(line.id(), e.getMessage());
            }
        }
        try {
            if (vaultStatus(false).changed()) {
                saveVault();
            }
            List<String> missing = sync(root);
            if (!missing.isEmpty()) {
                failed.put("", notBrought(missing));
            }
            saveVault();
            if (remoteUrl(git(root)) != null && hasUpstream(git(root))
                    && count(git(root), "@{u}..HEAD") > 0) {
                send(root);
            }
        } catch (IOException e) {
            // Beside what Baixar could not bring, if it was said already.
            failed.merge("", e.getMessage(), (said, now) -> said + " " + now);
        }
        return failed;
    }

    /** As sync, for a track: its conflicts are kept apart, and an author's news come as suggestions. */
    private void syncLine(Line line, java.util.function.Function<String, String> titles, Listener listener) throws IOException {
        Git git = git(line.folder());
        boolean own = remoteUrl(git) != null;
        if (own) {
            git.run("fetch", "-q", "origin");
            if (hasUpstream(git) && count(git, "HEAD..@{u}") > 0) {
                download(line, titles);
            }
        }
        if (fromAuthor(line.folder())) {
            List<Suggestion> suggestions = downloadFromAuthor(line, titles);
            if (!suggestions.isEmpty()) {
                listener.suggested(line, suggestions);
            }
        }
        // Only to the user's own repository: a track of another person goes there once published.
        if (own && (!hasUpstream(git) || count(git, "@{u}..HEAD") > 0)) {
            send(line.folder());
        }
    }

    /** Baixar and Enviar of the vault; returns the tracks Baixar could not bring. */
    private List<String> sync(Path folder) throws IOException {
        Git git = git(folder);
        if (remoteUrl(git) == null) {
            return List.of();
        }
        git.run("fetch", "-q", "origin");
        List<String> missing = List.of();
        if (hasUpstream(git)) {
            if (count(git, "HEAD..@{u}") > 0) {
                missing = download(folder);
            }
            if (count(git, "@{u}..HEAD") > 0) {
                send(folder);
            }
        } else {
            send(folder);
        }
        return missing;
    }

    /** A version made in a detached submodule would be lost: the work goes on a branch first. */
    private void onBranch(Git git) throws IOException {
        if (!hasCommits(git)) {
            return;
        }
        Git.Result branch = git.run("symbolic-ref", "-q", "HEAD");
        if (!branch.ok()) {
            git.check("checkout", "-q", "-B", BRANCH);
            if (remoteUrl(git) != null && git.run("rev-parse", "-q", "--verify", "origin/" + BRANCH).ok()) {
                git.run("branch", "-q", "--set-upstream-to=origin/" + BRANCH);
            }
        }
    }

    private static Path gitDir(Path folder) throws IOException {
        Path dot = folder.resolve(".git");
        if (Files.isRegularFile(dot)) {
            // A submodule's .git is a file: "gitdir: ../.git/modules/trilha".
            String line = Files.readString(dot).strip();
            if (line.startsWith("gitdir:")) {
                return folder.resolve(line.substring(7).strip()).normalize();
            }
        }
        return dot;
    }

    /** The link of the repository of the vault or of a track, or null when it has none or is no repository. */
    public String remote(Path folder) {
        if (!Files.exists(folder.resolve(".git"))) {
            return null;
        }
        try {
            return remoteUrl(git(folder));
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * The repository of the vault or of a track, as Configurações sets it: the link it sends to and
     * downloads from, sending nothing; an empty link takes it away. A track's link also goes into
     * the vault's, as Publicar does.
     */
    public void setRemote(Path folder, String url) throws IOException {
        String link = url == null ? "" : url.strip();
        if (link.startsWith("-")) {
            throw new IOException("Link de repositório inválido");
        }
        if (!Files.exists(folder.resolve(".git"))) {
            throw new IOException("Sem versões ainda: comece a guardar versões em Versões");
        }
        Git git = git(folder);
        if (link.isEmpty()) {
            if (remoteUrl(git) != null) {
                git.check("remote", "remove", "origin");
            }
            return;
        }
        if (remoteUrl(git) == null) {
            git.check("remote", "add", "origin", link);
        } else {
            git.check("remote", "set-url", "origin", link);
        }
        if (!folder.equals(root) && started() && registered(folder)) {
            Git vault = git(root);
            String key = submoduleKey(name(folder));
            if (key != null) {
                vault.check("config", "-f", ".gitmodules", key + ".url", link);
                vault.run("submodule", "sync", "-q", "--", name(folder));
                vault.check("add", "--", ".gitmodules");
                if (hasStaged(vault)) {
                    commit(vault, "Repositório de " + name(folder), false, ".gitmodules");
                }
            }
        }
    }

    static String remoteUrl(Git git) throws IOException {
        return remoteUrl(git, "origin");
    }

    private static String remoteUrl(Git git, String name) throws IOException {
        Git.Result url = git.run("remote", "get-url", name);
        return url.ok() && !url.output().isBlank() ? url.output().strip() : null;
    }

    private static boolean hasCommits(Git git) throws IOException {
        return git.run("rev-parse", "-q", "--verify", "HEAD").ok();
    }

    private static boolean hasStaged(Git git) throws IOException {
        return !git.run("diff", "--cached", "--quiet").ok();
    }

    private void commit(Git git, String message) throws IOException {
        commit(git, message, false);
    }

    private void commit(Git git, String message, boolean allowEmpty, String... only) throws IOException {
        List<String> command = new ArrayList<>(identity(git));
        // A version is saved without asking anything, so never with a signature that asks for a password.
        command.add("-c");
        command.add("commit.gpgsign=false");
        command.add("commit");
        command.add("-q");
        command.add("--no-verify");
        if (allowEmpty) {
            command.add("--allow-empty");
        }
        command.add("-m");
        command.add(message);
        if (only.length > 0) {
            command.add("--");
            command.addAll(List.of(only));
        }
        Git.Result result = git.run(command);
        if (!result.ok()) {
            throw new IOException("Não foi possível salvar a versão: " + result.lastLine());
        }
    }

    /** The author of the versions: git's own, or the note's author of Configurações, or Kvasir. */
    private List<String> identity(Git git) throws IOException {
        List<String> options = new ArrayList<>();
        GitSettings settings = GitSettings.current();
        // The name and e-mail of Configurações › Git come before git's own.
        if (!settings.name().isEmpty()) {
            options.add("-c");
            options.add("user.name=" + settings.name());
        } else if (git.run("config", "user.name").output().isBlank()) {
            String name = author.get();
            options.add("-c");
            options.add("user.name=" + (name == null || name.isBlank() ? "Kvasir" : name.strip()));
        }
        if (!settings.email().isEmpty()) {
            options.add("-c");
            options.add("user.email=" + settings.email());
        } else if (git.run("config", "user.email").output().isBlank()) {
            options.add("-c");
            options.add("user.email=kvasir@localhost");
        }
        return options;
    }

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** "Versão de 17/12/2026 05:50: 5 cards alterados", or the message of Configurações › Git. */
    static String message(Status status) {
        return message(null, status);
    }

    static String message(String track, Status status) {
        String what = status.problem() == null && status.changed()
                ? new Status(status.cards(), status.files(), 0, 0, true, null).text() : "";
        return GitSettings.current().message(track, what, CalendarSettings.now());
    }

    /**
     * Ao abrir o app: the tracks of other people whose authors have news, by name, with how many
     * versions; it only looks (fetch), and downloads nothing.
     */
    public Map<String, Integer> authorNews(List<Line> lines) {
        Map<String, Integer> news = new java.util.LinkedHashMap<>();
        try {
            upgradeAuthorMarks(lines);
        } catch (IOException e) {
            // A track whose mark could not be upgraded is looked at as it is.
        }
        for (Line line : lines) {
            try {
                String ref = authorRef(line.folder());
                if (ref != null) {
                    int count = authorNews(git(line.folder()), ref, true);
                    if (count > 0) {
                        news.put(line.name(), count);
                    }
                }
            } catch (IOException e) {
                // A track that cannot be looked at is left out.
            }
        }
        return news;
    }
}

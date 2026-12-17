package io.github.luanfrombrazil.secondbrain.versions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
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
    private static final String APP_FOLDER = ".secondbrain";
    /** What never goes to git: the books, the cache, the copies of before a migration, the lock. */
    static final List<String> IGNORED = List.of("library/", "cache/", "migrated-v1/", "lock", "library-cache.yaml");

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
    public record Status(int cards, int files, int ahead, int behind, boolean remote, String problem) {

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

    /** The lines of .secondbrain/.gitignore that keep the books and the cache out. */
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
        String url = remoteUrl(track);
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
        return status(line.folder(), line.notes(), false, fetch);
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
            for (String line : changes.output().split("\n")) {
                if (line.length() < 4) {
                    continue;
                }
                String path = line.substring(3);
                int arrow = path.indexOf(" -> ");
                if (arrow >= 0) {
                    path = path.substring(arrow + 4);
                }
                if (path.startsWith("\"") && path.endsWith("\"")) {
                    path = path.substring(1, path.length() - 1);
                }
                String card = cardOf(path, notes);
                if (card != null) {
                    cards.add(card);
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
            if (remote && git.run("rev-parse", "-q", "--verify", "@{u}").ok()) {
                ahead = count(git, "@{u}..HEAD");
                behind = count(git, "HEAD..@{u}");
            } else if (remote) {
                // Never sent: everything here is still to be sent.
                ahead = hasCommits(git) ? Math.max(1, count(git, "HEAD")) : 0;
                remote = false;
            }
            return new Status(cards.size(), files, ahead, behind, remote, null);
        } catch (IOException e) {
            return new Status(0, 0, 0, 0, false, e.getMessage());
        }
    }

    /** The card of a changed file: its .properties/cards/<id>.yaml, or its note. */
    static String cardOf(String path, Map<String, String> notes) {
        String prefix = ".properties/cards/";
        if (path.startsWith(prefix) && path.endsWith(".yaml")) {
            return path.substring(prefix.length(), path.length() - ".yaml".length());
        }
        return notes.get(path);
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
            commit(track, message(status(line, false)));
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
            commit(git, message(vaultStatus(false)));
        }
    }

    /** The vault's repository moves to the track's last version, so a clone of it finds the track as it is. */
    private void pointAt(Line line) throws IOException {
        if (!started() || !registered(line.folder())) {
            return;
        }
        Git vault = git(root);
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

    /** Baixar: brings the versions from there; when both sides changed, the two are joined. */
    public void download(Path folder) throws IOException {
        Git git = git(folder);
        onBranch(git);
        if (Files.exists(gitDir(folder).resolve("shallow"))) {
            git.run("fetch", "-q", "--unshallow", "origin");
        }
        Git.Result fast = git.run("pull", "-q", "--no-rebase", "--ff-only");
        if (!fast.ok()) {
            Git.Result joined = git.run("pull", "-q", "--no-rebase", "--no-edit");
            if (!joined.ok()) {
                git.run("merge", "--abort");
                throw new IOException("As mudanças daqui e as de lá mexem nos mesmos pontos. Salve uma versão e tente de novo, "
                        + "ou resolva no git: " + joined.lastLine());
            }
        }
        if (folder.equals(root)) {
            // Tracks that came with the news are cloned into their folders.
            for (String path : submodulePaths()) {
                Path track = root.resolve(path);
                if (!Files.exists(track.resolve(".git"))) {
                    git.run("submodule", "update", "--init", "--", path);
                    onBranch(git(track));
                }
            }
        }
    }

    /** Enviar: the versions saved here go there. */
    public void send(Path folder) throws IOException {
        Git git = git(folder);
        onBranch(git);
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
        Map<String, String> failed = new LinkedHashMap<>();
        for (Line line : lines) {
            try {
                Status status = status(line, false);
                if (status.changed()) {
                    save(line);
                }
                sync(line.folder());
            } catch (IOException e) {
                failed.put(line.id(), e.getMessage());
            }
        }
        try {
            if (vaultStatus(false).changed()) {
                saveVault();
            }
            sync(root);
            saveVault();
            if (remoteUrl(git(root)) != null && git(root).run("rev-parse", "-q", "--verify", "@{u}").ok()
                    && count(git(root), "@{u}..HEAD") > 0) {
                send(root);
            }
        } catch (IOException e) {
            failed.put("", e.getMessage());
        }
        return failed;
    }

    private void sync(Path folder) throws IOException {
        Git git = git(folder);
        if (remoteUrl(git) == null) {
            return;
        }
        git.run("fetch", "-q", "origin");
        if (git.run("rev-parse", "-q", "--verify", "@{u}").ok()) {
            if (count(git, "HEAD..@{u}") > 0) {
                download(folder);
            }
            if (count(git, "@{u}..HEAD") > 0) {
                send(folder);
            }
        } else {
            send(folder);
        }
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

    static String remoteUrl(Git git) throws IOException {
        Git.Result url = git.run("remote", "get-url", "origin");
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

    /** The author of the versions: git's own, or the note's author of Configurações, or SecondBrain. */
    private List<String> identity(Git git) throws IOException {
        List<String> options = new ArrayList<>();
        if (git.run("config", "user.name").output().isBlank()) {
            String name = author.get();
            options.add("-c");
            options.add("user.name=" + (name == null || name.isBlank() ? "SecondBrain" : name.strip()));
        }
        if (git.run("config", "user.email").output().isBlank()) {
            options.add("-c");
            options.add("user.email=secondbrain@localhost");
        }
        return options;
    }

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** "Versão de 17/12/2026 05:50: 5 cards alterados". */
    static String message(Status status) {
        String what = status.problem() == null && status.changed()
                ? ": " + new Status(status.cards(), status.files(), 0, 0, true, null).text() : "";
        return "Versão de " + LocalDateTime.now().format(WHEN) + what;
    }
}

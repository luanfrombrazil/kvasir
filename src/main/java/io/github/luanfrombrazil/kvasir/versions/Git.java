package io.github.luanfrombrazil.kvasir.versions;

import io.github.luanfrombrazil.kvasir.system.OperatingSystem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Runs the git of the system in a folder (D-87). Never asks anything on a terminal: a password
 * comes only as the GitHub token of Configurações, passed in the environment, never written in
 * the repository's config. Works the same on Windows and Linux.
 */
public final class Git {

    /** What git said: its exit code and its output, errors included. */
    public record Result(int exit, String output) {
        public boolean ok() {
            return exit == 0;
        }

        /** The last line of the output, which is usually the reason of a failure. */
        public String lastLine() {
            return output.strip().lines().reduce((a, b) -> b).orElse("");
        }
    }

    private static final long SECONDS = 300;

    private final Path folder;
    private final String token;

    /** @param token the GitHub token for https, or null */
    public Git(Path folder, String token) {
        this.folder = folder;
        this.token = token == null || token.isBlank() ? null : token.strip();
    }

    public Path folder() {
        return folder;
    }

    /** Whether git is installed. */
    public static boolean available() {
        try {
            return new Git(Path.of(System.getProperty("user.home")), null).run("--version").ok();
        } catch (IOException e) {
            return false;
        }
    }

    public Result run(String... arguments) throws IOException {
        return run(List.of(arguments));
    }

    public Result run(List<String> arguments) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(GitSettings.current().executable(OperatingSystem.current().executable("git")));
        // Paths with accents come as they are, and never in quotes with octal escapes.
        command.add("-c");
        command.add("core.quotepath=false");
        command.addAll(arguments);
        ProcessBuilder builder = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true);
        Map<String, String> environment = builder.environment();
        environment.put("GIT_TERMINAL_PROMPT", "0");
        environment.put("LC_ALL", "C");
        environment.put("LANG", "C");
        // Submodules with a local path (./trilha) are allowed: the tracks of the vault are such.
        int count = 0;
        environment.put("GIT_CONFIG_KEY_" + count, "protocol.file.allow");
        environment.put("GIT_CONFIG_VALUE_" + count++, "always");
        if (token != null) {
            // GitHub takes the token as x-access-token; GitLab as oauth2; Gitea takes any name.
            GitSettings settings = GitSettings.current();
            String user = settings.github() ? "x-access-token" : "oauth2";
            String basic = java.util.Base64.getEncoder()
                    .encodeToString((user + ":" + token).getBytes(StandardCharsets.UTF_8));
            environment.put("GIT_CONFIG_KEY_" + count, "http." + settings.host() + "/.extraheader");
            environment.put("GIT_CONFIG_VALUE_" + count++, "Authorization: Basic " + basic);
        }
        environment.put("GIT_CONFIG_COUNT", Integer.toString(count));
        Process process;
        try {
            process = builder.start();
        } catch (IOException noGit) {
            throw new IOException(GitSettings.current().executable().isEmpty() ? "O git não foi encontrado"
                    : "O git não foi encontrado em " + GitSettings.current().executable());
        }
        process.getOutputStream().close();
        CompletableFuture<byte[]> said = CompletableFuture.supplyAsync(() -> {
            try {
                return process.getInputStream().readAllBytes();
            } catch (IOException e) {
                return new byte[0];
            }
        });
        try {
            if (!process.waitFor(SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("O git demorou demais");
            }
            return new Result(process.exitValue(), new String(said.get(), StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrompido");
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IOException(e.getCause());
        }
    }

    /** Runs and fails with git's own reason when it fails. */
    public String check(String... arguments) throws IOException {
        Result result = run(arguments);
        if (!result.ok()) {
            throw new IOException(result.lastLine().isEmpty() ? "O git falhou" : result.lastLine());
        }
        return result.output();
    }
}

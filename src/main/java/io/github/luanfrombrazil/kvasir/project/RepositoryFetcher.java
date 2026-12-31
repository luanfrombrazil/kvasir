package io.github.luanfrombrazil.kvasir.project;

import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * Fills in what the link of a Projeto lacks, away from the window's thread; offline, the link
 * stays as it is and is tried again later.
 */
public final class RepositoryFetcher {

    private final RepositorySource source;
    private final Executor background;
    private final Set<String> pending = ConcurrentHashMap.newKeySet();

    public RepositoryFetcher(RepositorySource source, Executor background) {
        this.source = source;
        this.background = background;
    }

    public RepositoryFetcher(RepositorySource source) {
        this(source, command -> Thread.ofVirtual().start(command));
    }

    /**
     * Whether the repository's data is to be fetched: it has none, or none from today, the day of
     * the app's calendar that is also the day the data fetched now is marked with.
     */
    public static boolean due(RepositoryProperty.Repository repository, LocalDate today) {
        return repository != null && !today.toString().equals(repository.fetched());
    }

    /**
     * The repository with its data, marked as fetched on that day, or empty when it could not be
     * had now or is already being fetched.
     */
    public CompletableFuture<Optional<RepositoryProperty.Repository>> complete(String url, LocalDate day) {
        if (!pending.add(url)) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        CompletableFuture<Optional<RepositoryProperty.Repository>> result = new CompletableFuture<>();
        background.execute(() -> {
            try {
                result.complete(Optional.of(source.fetch(url, day)));
            } catch (IOException | RuntimeException e) {
                result.complete(Optional.empty());
            } finally {
                pending.remove(url);
            }
        });
        return result;
    }
}

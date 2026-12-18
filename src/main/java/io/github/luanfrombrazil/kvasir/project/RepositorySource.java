package io.github.luanfrombrazil.kvasir.project;

import io.github.luanfrombrazil.kvasir.property.RepositoryProperty;

import java.io.IOException;

/**
 * Where the data of a repository comes from. The app uses {@link GitHubSource}, on the network;
 * the tests give their own, so they never touch the internet.
 */
public interface RepositorySource {

    /** The data of the repository at that link; fails when offline or when it is not a repository. */
    RepositoryProperty.Repository fetch(String url) throws IOException;
}

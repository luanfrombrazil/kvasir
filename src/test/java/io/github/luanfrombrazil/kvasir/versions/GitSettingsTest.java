package io.github.luanfrombrazil.kvasir.versions;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Configurações › Git: the message of a version, the server and the git to run. */
class GitSettingsTest {

    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 12, 30, 1, 5);

    @Test
    void theMessageHasItsPlaceholders() {
        assertEquals("Versão de 30/12/2026 01:05: 2 cards alterados",
                GitSettings.DEFAULT.message("Cálculo", "2 cards alterados", WHEN));
        assertEquals("Versão de 30/12/2026 01:05", GitSettings.DEFAULT.message("Cálculo", "", WHEN));
        GitSettings own = GitSettings.DEFAULT.withMessage("{trilha} · {data} · {mudanças}");
        assertEquals("Cálculo · 30/12/2026 01:05 · 1 card alterado", own.message("Cálculo", "1 card alterado", WHEN));
        assertEquals(GitSettings.DEFAULT_MESSAGE, GitSettings.DEFAULT.withMessage(" ").message());
    }

    @Test
    void theServerIsGitHubUnlessAnotherIsGiven() {
        assertTrue(GitSettings.DEFAULT.github());
        assertEquals("https://github.com", GitSettings.DEFAULT.host());
        assertTrue(GitSettings.DEFAULT.withServer("https://github.com/").github());
        GitSettings gitlab = GitSettings.DEFAULT.withServer("gitlab.com/");
        assertFalse(gitlab.github());
        assertEquals("https://gitlab.com", gitlab.host());
        assertEquals("git", GitSettings.DEFAULT.executable("git"));
        assertEquals("/opt/git/bin/git", GitSettings.DEFAULT.withExecutable("/opt/git/bin/git").executable("git"));
        GitSettings all = GitSettings.DEFAULT.withIdentity("Luan", "luan@exemplo.com").withCheckOnOpen(false).withMessage("x");
        assertEquals(all, GitSettings.fromData(all.toData()));
        // Only GitHub for now: a GitLab kept from before is read back as GitHub.
        assertTrue(GitSettings.fromData(gitlab.toData()).github());
    }
}

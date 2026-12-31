package io.github.luanfrombrazil.kvasir.update;

import io.github.luanfrombrazil.kvasir.system.OperatingSystem;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * How this copy of the app was installed, and so how a new version takes its place: the AppImage
 * on Linux is swapped for the new one, the installer .exe on Windows is run.
 */
public sealed interface Installation permits Installation.AppImage, Installation.WindowsSetup {

    /** Whether the file of a Release is the one for this installation. */
    boolean fits(String fileName);

    /** Where the file of the Release is downloaded. */
    Path downloadTo(Release release);

    /**
     * Puts the downloaded file in its place.
     *
     * @return the command that installs and opens the new version, run once the app has closed
     */
    List<String> put(Path downloaded) throws IOException;

    /**
     * The installation of the app running on this system; empty where the app cannot update
     * itself (on Mac, or on Linux outside an AppImage).
     *
     * @param env  the environment, where the AppImage gives its own path in APPIMAGE
     * @param temp the folder for the installer of Windows
     */
    static Optional<Installation> of(OperatingSystem system, Function<String, String> env, Path temp) {
        return switch (system) {
            case WINDOWS -> Optional.of(new WindowsSetup(temp));
            case LINUX -> Optional.ofNullable(env.apply("APPIMAGE")).filter(path -> !path.isBlank())
                    .map(path -> new AppImage(Path.of(path)));
            case MAC -> Optional.empty();
        };
    }

    /** The AppImage file the app runs from: the new one is downloaded beside it and takes its name. */
    record AppImage(Path file) implements Installation {

        @Override
        public boolean fits(String fileName) {
            return fileName.endsWith(".AppImage");
        }

        @Override
        public Path downloadTo(Release release) {
            return file.resolveSibling("." + file.getFileName() + ".download");
        }

        @Override
        public List<String> put(Path downloaded) throws IOException {
            Set<PosixFilePermission> permissions = EnumSet.copyOf(Files.getPosixFilePermissions(downloaded));
            permissions.addAll(List.of(PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE,
                    PosixFilePermission.OTHERS_EXECUTE));
            Files.setPosixFilePermissions(downloaded, permissions);
            // The running AppImage stays mounted: the file can be replaced under it.
            Files.move(downloaded, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return List.of(file.toString());
        }
    }

    /** Installed by the installer .exe, which installs the new version over it. */
    record WindowsSetup(Path folder) implements Installation {

        @Override
        public boolean fits(String fileName) {
            return fileName.endsWith(".exe");
        }

        @Override
        public Path downloadTo(Release release) {
            return folder.resolve(release.fileName());
        }

        @Override
        public List<String> put(Path downloaded) {
            return List.of(downloaded.toString());
        }
    }
}

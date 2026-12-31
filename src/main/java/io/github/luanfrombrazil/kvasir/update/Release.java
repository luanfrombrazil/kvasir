package io.github.luanfrombrazil.kvasir.update;

/**
 * A Release of the app on GitHub, with the file of it that fits this computer.
 *
 * @param url the address that downloads the file
 */
public record Release(Version version, String fileName, String url) {
}

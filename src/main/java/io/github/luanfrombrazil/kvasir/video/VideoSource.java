package io.github.luanfrombrazil.kvasir.video;

import java.io.IOException;
import java.time.LocalDate;

/**
 * Where the data of a video comes from. The app uses {@link YouTubeSource}, on the network; the
 * tests give their own, so they never touch the internet.
 */
public interface VideoSource {

    /**
     * What is known about a video.
     *
     * @param published   the day it was published, or null when the page does not say
     * @param thumbnailUrl the address of its thumbnail, or null
     * @param duration     how long it is, such as "12:34", or null when the page does not say
     */
    record Info(String title, String channel, LocalDate published, String thumbnailUrl, String duration) {

        public Info(String title, String channel, LocalDate published, String thumbnailUrl) {
            this(title, channel, published, thumbnailUrl, null);
        }
    }

    /** The data of the video at that link; fails when offline or when the link is not a video. */
    Info fetch(String url) throws IOException;

    /** The bytes at an address, for the thumbnail. */
    byte[] download(String url) throws IOException;
}

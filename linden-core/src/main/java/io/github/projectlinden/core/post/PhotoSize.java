package io.github.projectlinden.core.post;

/**
 * Which version of a photo a file is: the small preview the feed shows, or the full photo, loaded only when tapped.
 */
public enum PhotoSize {

    PREVIEW("preview", 256 * 1024),
    FULL("full", 8 * 1024 * 1024);

    private final String storedName;
    private final int maxBytes;

    PhotoSize(String storedName, int maxBytes) {
        this.storedName = storedName;
        this.maxBytes = maxBytes;
    }

    /**
     * The largest sealed file of this size – the same limits as V5's checks (decided 2026-12-31): a 720 px preview
     * fits in 256 KB, a 2560 px photo in 8 MB.
     */
    public int maxBytes() {
        return maxBytes;
    }

    /**
     * The name in the database ({@code post_file.size}) and in the storage address – lower case, never changes.
     */
    public String storedName() {
        return storedName;
    }
}

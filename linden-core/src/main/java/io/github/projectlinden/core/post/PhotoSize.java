package io.github.projectlinden.core.post;

/**
 * Which version of a photo a file is: the small preview the feed shows, or the full photo, loaded only when tapped.
 */
public enum PhotoSize {

    PREVIEW("preview"),
    FULL("full");

    private final String storedName;

    PhotoSize(String storedName) {
        this.storedName = storedName;
    }

    /**
     * The name in the database ({@code post_file.size}) and in the storage address – lower case, never changes.
     */
    public String storedName() {
        return storedName;
    }
}

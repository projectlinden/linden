package io.github.projectlinden.core.post;

/**
 * A photo file is larger than its size allows ({@link PhotoSize#maxBytes()}) – refused before anything is stored.
 */
public class PhotoTooLargeException extends RuntimeException {

    public PhotoTooLargeException() {
        super("The photo file is too large");
    }
}

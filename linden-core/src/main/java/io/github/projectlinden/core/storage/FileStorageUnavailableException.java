package io.github.projectlinden.core.storage;

/**
 * Object storage couldn't do what was asked – down, too slow, or it refused our key. The API answers
 * {@code 503 service_unavailable}; the phone keeps its files and offers <i>Try again</i>. Never carries the key or any
 * bytes: only the reason, for the log.
 */
public class FileStorageUnavailableException extends RuntimeException {

    public FileStorageUnavailableException(String reason, Throwable cause) {
        super(reason, cause);
    }
}

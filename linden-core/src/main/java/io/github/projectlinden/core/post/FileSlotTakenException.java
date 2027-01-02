package io.github.projectlinden.core.post;

/**
 * This photo file of the glimt has arrived already (threat model 2) – a file is stored once and never overwritten.
 * The phone treats it as done: the first upload got through.
 */
public class FileSlotTakenException extends RuntimeException {

    public FileSlotTakenException() {
        super("This photo file has arrived already");
    }
}

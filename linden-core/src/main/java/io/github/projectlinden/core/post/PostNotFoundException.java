package io.github.projectlinden.core.post;

/**
 * The glimt doesn't exist – or it isn't the caller's to change: someone else's, or in a circle the caller is no longer
 * in. All deliberately the same (threat model 1), so nobody learns which glimt exist by trying ids. Carries no id.
 */
public class PostNotFoundException extends RuntimeException {

    public PostNotFoundException() {
        super("The post does not exist, or it isn't the caller's");
    }
}

package io.github.projectlinden.core.post;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One page of the feed, newest first – and where the next one starts.
 *
 * @param posts the glimt on this page, at most the page size asked for
 * @param next  the position to continue after, or {@code null} when there is nothing older
 */
public record FeedPage(List<Post> posts, @Nullable FeedPosition next) {

    /**
     * Glimt per page when the phone doesn't say (decided 2026-12-31).
     */
    public static final int DEFAULT_SIZE = 20;

    /**
     * The most glimt one page may hold (decided 2026-12-31) – a bigger page is refused, never cut quietly.
     */
    public static final int MAX_SIZE = 50;

    public FeedPage {
        posts = List.copyOf(posts);   // a page never changes after it was made
    }
}

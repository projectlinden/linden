package io.github.projectlinden.api.post;

import io.github.projectlinden.core.post.FeedPage;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One page of a feed as the API returns it: the glimt, newest first, and {@code next} – the cursor to send back as
 * {@code after} for the older ones, or {@code null} when there are none.
 */
public record FeedResponse(List<PostResponse> items, @Nullable String next) {

    static FeedResponse from(FeedPage page) {
        return new FeedResponse(page.posts().stream().map(PostResponse::from).toList(),
                page.next() == null ? null : FeedCursor.encode(page.next()));
    }
}

package io.github.projectlinden.api.post;

import io.github.projectlinden.api.security.AuthenticatedUser;
import io.github.projectlinden.core.post.CreatedPost;
import io.github.projectlinden.core.post.FeedPage;
import io.github.projectlinden.core.post.FeedPosition;
import io.github.projectlinden.core.post.PostService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;
import java.util.UUID;

/**
 * Glimt of the logged-in user's circles. Every rule lives in {@link PostService}; this class only speaks HTTP.
 */
@RestController
@RequestMapping("/api/v1")
class PostController {

    private final PostService postService;

    PostController(PostService postService) {
        this.postService = postService;
    }

    /**
     * Posts a glimt under the id the phone chose (SEC-024): {@code 201} when it is new, {@code 200} when it is the
     * phone's own retry after a lost answer (the glimt it already posted, unchanged). No {@code Location}: there is no
     * address for a single glimt – the phone knows the id, and the feed shows it.
     */
    @PostMapping("/circles/{circleId}/posts")
    ResponseEntity<PostResponse> createPost(@AuthenticationPrincipal Jwt token,
                                            @PathVariable("circleId") UUID circleId,
                                            @Valid @RequestBody CreatePostRequest request) {
        // @Valid has checked all three: the id's form, a payload of at least 1 byte, 0 to 4 photos
        UUID postId = UUID.fromString(Objects.requireNonNull(request.id()));
        byte[] payload = Objects.requireNonNull(request.payload());
        int photoCount = Objects.requireNonNull(request.photoCount());
        CreatedPost result = postService.createPost(AuthenticatedUser.idOf(token), circleId, postId, payload, photoCount);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(PostResponse.from(result.post()));
    }

    /**
     * One circle's feed, newest first – only for a member (else the same 404 as a circle that doesn't exist). Never
     * cached (threat model 8): a removed member's browser or a proxy must not keep serving it.
     *
     * @param after the {@code next} of the previous page, or none for the first page
     * @param limit glimt per page, 1 to 50 – anything else is 400
     */
    @GetMapping("/circles/{circleId}/posts")
    ResponseEntity<FeedResponse> circleFeed(@AuthenticationPrincipal Jwt token,
                                            @PathVariable("circleId") UUID circleId,
                                            @RequestParam(name = "after", required = false) @Nullable String after,
                                            @RequestParam(name = "limit", defaultValue = "" + FeedPage.DEFAULT_SIZE)
                                            @Min(1) @Max(FeedPage.MAX_SIZE) int limit) {
        FeedPage page = postService.findPosts(AuthenticatedUser.idOf(token), circleId, positionIn(after), limit);
        return neverCached(page);
    }

    /**
     * The All feed: every circle the caller is in now, newest first. Never cached (threat model 8).
     *
     * @param after the {@code next} of the previous page, or none for the first page
     * @param limit glimt per page, 1 to 50 – anything else is 400
     */
    @GetMapping("/posts")
    ResponseEntity<FeedResponse> allFeed(@AuthenticationPrincipal Jwt token,
                                         @RequestParam(name = "after", required = false) @Nullable String after,
                                         @RequestParam(name = "limit", defaultValue = "" + FeedPage.DEFAULT_SIZE)
                                         @Min(1) @Max(FeedPage.MAX_SIZE) int limit) {
        FeedPage page = postService.findAllPosts(AuthenticatedUser.idOf(token), positionIn(after), limit);
        return neverCached(page);
    }

    private static @Nullable FeedPosition positionIn(@Nullable String after) {
        return after == null ? null : FeedCursor.decode(after);
    }

    private static ResponseEntity<FeedResponse> neverCached(FeedPage page) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(FeedResponse.from(page));
    }
}

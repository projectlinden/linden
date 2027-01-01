package io.github.projectlinden.api.post;

import io.github.projectlinden.api.security.AuthenticatedUser;
import io.github.projectlinden.core.post.CreatedPost;
import io.github.projectlinden.core.post.PostService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;
import java.util.UUID;

/**
 * Glimt of the logged-in user's circles. Every rule lives in {@link PostService}; this class only speaks HTTP.
 */
@RestController
@RequestMapping("/api/v1/circles/{circleId}/posts")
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
    @PostMapping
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
}

package io.github.projectlinden.api.post;

import io.github.projectlinden.api.security.AuthenticatedUser;
import io.github.projectlinden.core.post.FileUpload;
import io.github.projectlinden.core.post.PhotoSize;
import io.github.projectlinden.core.post.PostFileService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * The photo files of a glimt – up and down. Every rule lives in {@link PostFileService}; this class only speaks HTTP.
 */
@RestController
@RequestMapping("/api/v1/posts/{postId}/files")
class PostFileController {

    private final PostFileService postFileService;

    PostFileController(PostFileService postFileService) {
        this.postFileService = postFileService;
    }

    /**
     * Uploads one sealed photo file – the raw bytes as the body, nothing else: no file name, no content type is kept
     * (threat model 3). The body's size was counted on the way in ({@code RequestBodyLimitFilter}). {@code 201} once
     * stored; the same file again is {@code 409 file_slot_taken}, which the phone counts as done.
     *
     * @param position which photo, 1 to 4 (the service checks it against the glimt's own count)
     * @param size     {@code preview} or {@code full}
     */
    @PutMapping(path = "/{position}/{size}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    FileUploadResponse uploadFile(@AuthenticationPrincipal Jwt token,
                                  @PathVariable("postId") UUID postId,
                                  @PathVariable("position") @Min(1) @Max(4) int position,
                                  @PathVariable("size") @Pattern(regexp = "preview|full") String size,
                                  @RequestBody byte[] content) {
        FileUpload upload = postFileService.uploadFile(AuthenticatedUser.idOf(token), postId, position,
                photoSize(size), content);
        return new FileUploadResponse(upload.glimtFinished());
    }

    /**
     * Downloads one sealed photo file – for every member of the circle, once the glimt is finished. Whatever was
     * uploaded, the browser is told it is only bytes (threat model 3): don't guess the type ({@code nosniff}), save it
     * instead of showing it ({@code attachment}), run nothing in it ({@code sandbox}) – so a file made to look like a
     * web page can never run on our address. Never cached (threat model 8).
     */
    @GetMapping("/{position}/{size}")
    ResponseEntity<byte[]> downloadFile(@AuthenticationPrincipal Jwt token,
                                        @PathVariable("postId") UUID postId,
                                        @PathVariable("position") @Min(1) @Max(4) int position,
                                        @PathVariable("size") @Pattern(regexp = "preview|full") String size) {
        byte[] content = postFileService.readFile(AuthenticatedUser.idOf(token), postId, position, photoSize(size));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox")
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(content);
    }

    private static PhotoSize photoSize(String size) {
        return "preview".equals(size) ? PhotoSize.PREVIEW : PhotoSize.FULL;
    }
}

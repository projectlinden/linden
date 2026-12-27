package io.github.projectlinden.api.circle;

import io.github.projectlinden.api.security.AuthenticatedUser;
import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.circle.CreatedCircle;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Objects;
import java.util.UUID;

/**
 * Circles of the logged-in user. Every rule lives in {@link CircleService}; this class only speaks HTTP.
 */
@RestController
@RequestMapping("/api/v1/circles")
class CircleController {

    private final CircleService circleService;

    CircleController(CircleService circleService) {
        this.circleService = circleService;
    }

    /**
     * Creates a circle under the id the phone chose (SEC-024): {@code 201} with its address when it is new, {@code 200}
     * when it is the phone's own retry after a lost answer (the circle it already made, unchanged).
     */
    @PostMapping
    ResponseEntity<CircleResponse> createCircle(@AuthenticationPrincipal Jwt token,
                                                @Valid @RequestBody CreateCircleRequest request) {
        // @Valid has checked both: the id is a UUID version 4 in its one written form, the payload 1 to MAX bytes
        UUID circleId = UUID.fromString(Objects.requireNonNull(request.id()));
        byte[] payload = Objects.requireNonNull(request.payload());
        CreatedCircle result = circleService.createCircle(AuthenticatedUser.idOf(token), circleId, payload);
        CircleResponse body = CircleResponse.from(result.circle());
        if (!result.created()) {
            return ResponseEntity.ok(body);
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(circleId).toUri();
        return ResponseEntity.created(location).body(body);
    }

    /**
     * My circles, oldest first – the order comes from {@link CircleService} and is kept as it is.
     */
    @GetMapping
    CircleListResponse listCircles(@AuthenticationPrincipal Jwt token) {
        return CircleListResponse.from(circleService.findCirclesOf(AuthenticatedUser.idOf(token)));
    }

    /**
     * One circle, for one of its members. Not a member – or no such circle – becomes 404 (ApiExceptionHandler).
     */
    @GetMapping("/{circleId}")
    CircleResponse getCircle(@AuthenticationPrincipal Jwt token, @PathVariable("circleId") UUID circleId) {
        return CircleResponse.from(circleService.getCircle(circleId, AuthenticatedUser.idOf(token)));
    }

    /**
     * The circle's members, oldest first – for members only. The web app shows this right after joining (the circle as
     * it really is, never the names from the link) and on the circle's own screen.
     */
    @GetMapping("/{circleId}/members")
    MemberListResponse listMembers(@AuthenticationPrincipal Jwt token, @PathVariable("circleId") UUID circleId) {
        return MemberListResponse.from(circleService.findMembers(circleId, AuthenticatedUser.idOf(token)));
    }

    /**
     * I leave the circle. The rules (a new owner, or the circle is deleted) live in {@link CircleService#leaveCircle}.
     */
    @DeleteMapping("/{circleId}/members/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leaveCircle(@AuthenticationPrincipal Jwt token, @PathVariable("circleId") UUID circleId) {
        circleService.leaveCircle(circleId, AuthenticatedUser.idOf(token));
    }

    /**
     * Sets or replaces my own sealed profile in this circle – my name there, which the server can't read. Only
     * {@code me}: there is deliberately no endpoint for someone else's profile.
     */
    @PutMapping("/{circleId}/members/me/profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setOwnProfile(@AuthenticationPrincipal Jwt token, @PathVariable("circleId") UUID circleId,
                       @Valid @RequestBody SetProfileRequest request) {
        // @Valid has checked the profile: present, 1 to MAX_PROFILE_BYTES bytes
        byte[] profile = Objects.requireNonNull(request.profile());
        circleService.setOwnProfile(circleId, AuthenticatedUser.idOf(token), profile);
    }

    /**
     * The owner removes a member – takes effect on the member's next request.
     */
    @DeleteMapping("/{circleId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@AuthenticationPrincipal Jwt token, @PathVariable("circleId") UUID circleId,
                      @PathVariable("memberId") UUID memberId) {
        circleService.removeMember(circleId, AuthenticatedUser.idOf(token), memberId);
    }
}

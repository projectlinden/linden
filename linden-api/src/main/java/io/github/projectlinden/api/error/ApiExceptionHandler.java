package io.github.projectlinden.api.error;

import io.github.projectlinden.api.logging.CorrelationIdFilter;
import io.github.projectlinden.api.post.InvalidCursorException;
import io.github.projectlinden.core.account.AccountProvisioningUnavailableException;
import io.github.projectlinden.core.circle.AlreadyMemberException;
import io.github.projectlinden.core.circle.CannotRemoveYourselfException;
import io.github.projectlinden.core.circle.CircleIdTakenException;
import io.github.projectlinden.core.circle.MemberNotFoundException;
import io.github.projectlinden.core.circle.NotAMemberException;
import io.github.projectlinden.core.circle.NotCircleOwnerException;
import io.github.projectlinden.core.invitation.InvitationNotFoundException;
import io.github.projectlinden.core.post.FileSlotTakenException;
import io.github.projectlinden.core.post.PhotoTooLargeException;
import io.github.projectlinden.core.post.PostIdTakenException;
import io.github.projectlinden.core.post.PostNotFoundException;
import io.github.projectlinden.core.post.PostTooLargeException;
import io.github.projectlinden.core.storage.FileStorageUnavailableException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The one place where exceptions become HTTP responses (ENGINEERING.md § 7).
 *
 * <p>Every error is a Problem Details response (RFC 9457) with a stable {@code code} and the request's
 * {@code correlationId}. Clients never see internals – no stack traces, SQL or exception messages. The cause of an
 * unexpected error is logged, in a line that carries the same correlation ID.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /**
     * Errors Spring already knows (404, 405, 400, …): add the stable code and the correlation ID.
     */
    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(Exception exception, @Nullable Object body,
                                                                       HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(exception, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            problem.setDetail(detailFor(statusCode));
            problem.setProperty("code", codeFor(statusCode));
            addCorrelationId(problem);
        }
        return response;
    }

    /**
     * Invalid request body (Bean Validation): 400 with the field and the reason – never the rejected value, so content
     * is never echoed back (ENGINEERING.md § 7).
     */
    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
                                                                            HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = handleExceptionInternal(exception, null, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            List<Map<String, String>> errors = exception.getBindingResult().getFieldErrors().stream()
                    .map(error -> Map.of(
                            "field", error.getField(),
                            "reason", Objects.requireNonNullElse(error.getDefaultMessage(), "invalid")))
                    .toList();
            problem.setProperty("errors", errors);
        }
        return response;
    }

    /**
     * Not a member of the circle – or it does not exist: 404 for both, so nobody learns which circles exist by trying
     * ids. An expected case, not an error: logged at DEBUG only.
     */
    @ExceptionHandler(NotAMemberException.class)
    ProblemDetail handleNotAMember(NotAMemberException exception) {
        LOGGER.debug("Not a member of circle {} (or it does not exist)", exception.getCircleId());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "This circle doesn't exist, or you're not a member of it.");
        problem.setTitle("Circle not found");
        problem.setProperty("code", "circle_not_found");
        addCorrelationId(problem);
        return problem;
    }

    /**
     * The id the phone chose for a new circle belongs to a circle the caller isn't in (SEC-024) – the phone chooses a
     * new id and tries again. Neither the answer nor the log names the id.
     */
    @ExceptionHandler(CircleIdTakenException.class)
    ProblemDetail handleCircleIdTaken(CircleIdTakenException exception) {
        LOGGER.debug("Circle id taken");
        return problem(HttpStatus.CONFLICT, "Circle id taken",
                "This id is already in use. Choose a new one.", "circle_id_taken");
    }

    /**
     * The id the phone chose for a new glimt belongs to a glimt that isn't the caller's own (SEC-024) – the phone
     * chooses a new id and tries again. Neither the answer nor the log names the id.
     */
    @ExceptionHandler(PostIdTakenException.class)
    ProblemDetail handlePostIdTaken(PostIdTakenException exception) {
        LOGGER.debug("Post id taken");
        return problem(HttpStatus.CONFLICT, "Post id taken",
                "This id is already in use. Choose a new one.", "post_id_taken");
    }

    /**
     * The sealed glimt is larger than the limit – nothing was stored. The phone checks this before sending, so this
     * means an old app or a bug; the size is not logged.
     */
    @ExceptionHandler(PostTooLargeException.class)
    ProblemDetail handlePostTooLarge(PostTooLargeException exception) {
        LOGGER.debug("Post payload too large");
        return problem(HttpStatus.CONTENT_TOO_LARGE, "Post too large",
                "This glimt is too large to post.", "post_too_large");
    }

    /**
     * The glimt doesn't exist, isn't the caller's, or the caller left its circle – all the same 404 (threat model 1).
     * Neither the answer nor the log names the id.
     */
    @ExceptionHandler(PostNotFoundException.class)
    ProblemDetail handlePostNotFound(PostNotFoundException exception) {
        LOGGER.debug("Post not found (or not the caller's)");
        return problem(HttpStatus.NOT_FOUND, "Glimt not found",
                "This glimt doesn't exist, or it isn't yours.", "post_not_found");
    }

    /**
     * This photo file has arrived already (threat model 2) – never overwritten. The phone counts it as done.
     */
    @ExceptionHandler(FileSlotTakenException.class)
    ProblemDetail handleFileSlotTaken(FileSlotTakenException exception) {
        LOGGER.debug("Photo file slot taken");
        return problem(HttpStatus.CONFLICT, "Photo already uploaded",
                "This photo has arrived already.", "file_slot_taken");
    }

    /**
     * A photo file larger than its size allows – nothing was stored. The phone makes the sizes, so this means an old
     * app or a bug; the size is not logged.
     */
    @ExceptionHandler(PhotoTooLargeException.class)
    ProblemDetail handlePhotoTooLarge(PhotoTooLargeException exception) {
        LOGGER.debug("Photo file too large");
        return problem(HttpStatus.CONTENT_TOO_LARGE, "Photo too large",
                "This photo is too large to upload.", "photo_too_large");
    }

    /**
     * Object storage can't take or give a file right now: 503, so the app can say "try again". Nothing was kept. The
     * cause goes to the log; it never carries a file's bytes.
     */
    @ExceptionHandler(FileStorageUnavailableException.class)
    ProblemDetail handleStorageUnavailable(FileStorageUnavailableException exception) {
        LOGGER.warn("Object storage unavailable", exception);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                "We can't store your photo right now. Please try again in a moment.", "service_unavailable");
    }

    /**
     * The phone sent back a feed cursor the server never made (threat model 7). Neither the answer nor the log repeats
     * it.
     */
    @ExceptionHandler(InvalidCursorException.class)
    ProblemDetail handleInvalidCursor(InvalidCursorException exception) {
        LOGGER.debug("Invalid feed cursor");
        return problem(HttpStatus.BAD_REQUEST, "Invalid cursor",
                "This page of the feed can't be found. Start again from the newest.", "invalid_cursor");
    }

    /**
     * A member tried something only the owner may do. They know the circle exists, so 403 reveals nothing new.
     */
    @ExceptionHandler(NotCircleOwnerException.class)
    ProblemDetail handleNotCircleOwner(NotCircleOwnerException exception) {
        LOGGER.debug("Not the owner of circle {}", exception.getCircleId());
        return problem(HttpStatus.FORBIDDEN, "Not the circle's owner",
                "Only the circle's owner can do this.", "not_circle_owner");
    }

    /**
     * The person to act on is not in the circle – the owner sees the member list anyway, so this reveals nothing.
     */
    @ExceptionHandler(MemberNotFoundException.class)
    ProblemDetail handleMemberNotFound(MemberNotFoundException exception) {
        LOGGER.debug("Member not found in circle {}", exception.getCircleId());
        return problem(HttpStatus.NOT_FOUND, "Member not found",
                "This person isn't a member of the circle.", "member_not_found");
    }

    /**
     * Removing yourself is leaving – which has its own rules, so the client is pointed there.
     */
    @ExceptionHandler(CannotRemoveYourselfException.class)
    ProblemDetail handleCannotRemoveYourself(CannotRemoveYourselfException exception) {
        LOGGER.debug("Owner tried to remove themselves from circle {}", exception.getCircleId());
        return problem(HttpStatus.CONFLICT, "Use leave instead",
                "To leave a circle, use leave – it makes sure the circle keeps an owner.", "use_leave_instead");
    }

    /**
     * No open invitation matches – unknown, expired, used or cancelled. Always the same answer (SEC-002), so nobody
     * learns which links exist. The exception never carries the token, so nothing secret can reach the log.
     */
    @ExceptionHandler(InvitationNotFoundException.class)
    ProblemDetail handleInvitationNotFound() {
        LOGGER.debug("No open invitation matched");
        return problem(HttpStatus.NOT_FOUND, "Invitation not found",
                "This invitation doesn't work any more. Ask the person who invited you for a new one.",
                "invitation_not_found");
    }

    /**
     * Accepting an invitation to a circle the user is already in – the link is not used up.
     */
    @ExceptionHandler(AlreadyMemberException.class)
    ProblemDetail handleAlreadyMember(AlreadyMemberException exception) {
        LOGGER.debug("Already a member: {}", exception.getMessage());
        return problem(HttpStatus.CONFLICT, "Already a member",
                "You're already in this circle.", "already_member");
    }

    /**
     * Keycloak can't create the account right now – down, too slow or an error: 503, so the app can say "try again".
     * The invitation link stays usable. The cause goes to the log; it never carries the email.
     */
    @ExceptionHandler(AccountProvisioningUnavailableException.class)
    ProblemDetail handleAccountsUnavailable(AccountProvisioningUnavailableException exception) {
        LOGGER.warn("Keycloak couldn't create an account", exception);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                "We can't create your account right now. Please try again in a moment.", "service_unavailable");
    }

    /**
     * One Problem Details shape for every domain error: status, title, a human detail, a stable code, the correlation id.
     */
    private ProblemDetail problem(HttpStatus status, String title, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("code", code);
        addCorrelationId(problem);
        return problem;
    }

    /**
     * The database can't be reached right now – stopped, connection lost, or too slow: 503, so the app can say
     * "try again in a moment". Every other database error is a bug and stays a 500 ({@link #handleUnexpected}).
     */
    @ExceptionHandler({
            CannotCreateTransactionException.class,      // no connection when a transaction starts (a stopped database)
            DataAccessResourceFailureException.class,    // the connection broke during the work
            TransientDataAccessResourceException.class,  // the database was briefly unavailable
            QueryTimeoutException.class                  // the database didn't answer in time
    })
    ProblemDetail handleDatabaseUnavailable(Exception exception) {
        LOGGER.warn("Database unavailable while handling a request", exception);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "We can't reach our storage right now. Please try again in a moment.");
        problem.setTitle("Service unavailable");
        problem.setProperty("code", "service_unavailable");
        addCorrelationId(problem);
        return problem;
    }

    /**
     * Everything unexpected: 500, the cause only in the log, a calm message for the client.
     */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception exception) {
        LOGGER.error("Unexpected error while handling a request", exception);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on our side. Please try again later.");
        problem.setTitle("Internal error");
        problem.setProperty("code", "internal_error");
        addCorrelationId(problem);
        return problem;
    }

    /**
     * A stable, machine-readable code derived from the status, e.g. 404 → "not_found".
     */
    private static String codeFor(HttpStatusCode statusCode) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        return status == null ? "error_" + statusCode.value() : status.name().toLowerCase(Locale.ROOT);
    }

    /**
     * A calm, generic text – Spring's own details can reveal internals (e.g. "No static resource …").
     */
    private static String detailFor(HttpStatusCode statusCode) {
        return statusCode.is4xxClientError()
                ? "The request could not be handled. Check the address and the data you sent."
                : "Something went wrong on our side. Please try again later.";
    }

    private static void addCorrelationId(ProblemDetail problem) {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null) {
            problem.setProperty("correlationId", correlationId);
        }
    }
}

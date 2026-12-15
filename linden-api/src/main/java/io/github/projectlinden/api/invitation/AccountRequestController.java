package io.github.projectlinden.api.invitation;

import io.github.projectlinden.core.account.EmailAddress;
import io.github.projectlinden.core.invitation.AccountRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

/**
 * A new person asks for an account through an invitation – the only endpoint without a login (SEC-002). It answers
 * as little as possible: 202 and nothing else, whether the account is new, already existed or was already requested.
 */
@RestController
@RequestMapping("/api/v1/invitations")
class AccountRequestController {

    private final AccountRequestService accountRequestService;

    AccountRequestController(AccountRequestService accountRequestService) {
        this.accountRequestService = accountRequestService;
    }

    @PostMapping("/account")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void requestAccount(@Valid @RequestBody AccountRequest request) {
        // @Valid has checked: token and email present and not blank, the email at most 254 characters
        EmailAddress email;
        try {
            email = new EmailAddress(Objects.requireNonNull(request.email()));
        } catch (IllegalArgumentException _) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That doesn't look like an email address.");
        }
        accountRequestService.requestAccount(Objects.requireNonNull(request.token()), email);
    }
}

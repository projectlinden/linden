package io.github.projectlinden.core.account;

/**
 * The email already has an account. Never carries the email.
 */
public class AccountAlreadyExistsException extends RuntimeException {

    public AccountAlreadyExistsException() {
        super("An account with this email already exists");
    }
}

package io.github.projectlinden.core.account;

/**
 * The identity provider can't create the account right now – down, too slow or an error. Never carries the email.
 */
public class AccountProvisioningUnavailableException extends RuntimeException {

    public AccountProvisioningUnavailableException(Throwable cause) {
        super("The identity provider can't create the account right now", cause);
    }
}

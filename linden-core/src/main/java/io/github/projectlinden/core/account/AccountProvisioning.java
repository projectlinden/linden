package io.github.projectlinden.core.account;

/**
 * Creates accounts at the identity provider. Implemented outside core (the Keycloak adapter).
 */
public interface AccountProvisioning {

    /**
     * Creates an enabled account for this email – nothing else: no password, no name, no required action, no email
     * sent (ADR-0012). The username comes from the email.
     *
     * @throws AccountAlreadyExistsException           the email already has an account
     * @throws AccountProvisioningUnavailableException the identity provider can't be reached, is too slow or failed
     */
    void createAccount(EmailAddress email);
}

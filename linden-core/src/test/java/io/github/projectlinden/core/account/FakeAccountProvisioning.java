package io.github.projectlinden.core.account;

import java.util.ArrayList;
import java.util.List;

/**
 * Stands in for Keycloak in the invitation tests: it works, finds an existing account or is unavailable – and it
 * remembers every call, so a test can check that nothing was created when nothing should be.
 */
public class FakeAccountProvisioning implements AccountProvisioning {

    /** How the next calls behave. */
    public enum Behaviour { WORKS, ALREADY_EXISTS, UNAVAILABLE }

    private Behaviour behaviour = Behaviour.WORKS;
    private Runnable duringCall = () -> { };
    private final List<EmailAddress> calls = new ArrayList<>();
    private final List<EmailAddress> created = new ArrayList<>();

    public void behave(Behaviour next) {
        this.behaviour = next;
    }

    /** Runs while the "account is being created" – e.g. to look at the database from outside at that moment. */
    public void duringCall(Runnable action) {
        this.duringCall = action;
    }

    /** Back to {@link Behaviour#WORKS}, with no calls remembered – for tests that share one Spring context. */
    public void reset() {
        behaviour = Behaviour.WORKS;
        duringCall = () -> { };
        calls.clear();
        created.clear();
    }

    @Override
    public void createAccount(EmailAddress email) {
        calls.add(email);
        duringCall.run();
        switch (behaviour) {
            case WORKS -> created.add(email);
            case ALREADY_EXISTS -> throw new AccountAlreadyExistsException();
            case UNAVAILABLE -> throw new AccountProvisioningUnavailableException(new RuntimeException("fake outage"));
        }
    }

    /** Every address the service asked for, in order – also the refused ones. */
    public List<EmailAddress> calls() {
        return List.copyOf(calls);
    }

    /** The accounts that really "exist" now. */
    public List<EmailAddress> created() {
        return List.copyOf(created);
    }
}

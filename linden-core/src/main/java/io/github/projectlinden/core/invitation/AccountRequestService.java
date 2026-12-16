package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.account.AccountAlreadyExistsException;
import io.github.projectlinden.core.account.AccountProvisioning;
import io.github.projectlinden.core.account.EmailAddress;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A new person asks for an account through an invitation (ADR-0010, ADR-0012): mark the link, create the account –
 * nothing else. No membership: joining needs Accept by the logged-in person. No transaction is held while the identity
 * provider is asked – the mark is committed first, so a second request can't create a second account.
 */
@Service
public class AccountRequestService {

    private final InvitationRepository invitationRepository;
    private final AccountProvisioning accountProvisioning;
    private final TransactionTemplate ownTransaction;

    public AccountRequestService(InvitationRepository invitationRepository, AccountProvisioning accountProvisioning,
                                 PlatformTransactionManager transactionManager) {
        this.invitationRepository = invitationRepository;
        this.accountProvisioning = accountProvisioning;
        this.ownTransaction = new TransactionTemplate(transactionManager);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Success, "the email already has an account" and "already requested through this link" end the same way – quietly –
     * so nobody learns whether an address has an account (SEC-002 8.3, 10.6).
     *
     * @throws InvitationNotFoundException             malformed, unknown, expired, used or cancelled – always the same
     * @throws AccountProvisioningUnavailableException the identity provider can't be reached – the link stays usable
     */
    public void requestAccount(String rawToken, EmailAddress email) {
        InvitationToken token;
        try {
            token = new InvitationToken(rawToken);
        } catch (IllegalArgumentException _) {
            throw new InvitationNotFoundException();   // malformed looks exactly like unknown
        }
        byte[] fingerprint = token.fingerprint();

        Boolean marked = ownTransaction.execute(_ -> invitationRepository.markAccountRequested(fingerprint) == 1);
        if (!Boolean.TRUE.equals(marked)) {
            if (invitationRepository.findOpenByTokenHash(fingerprint).isEmpty()) {
                throw new InvitationNotFoundException();
            }
            return;   // already requested through this link: the same answer, nothing created
        }

        try {
            accountProvisioning.createAccount(email);
        } catch (AccountAlreadyExistsException _) {
            undoMark(fingerprint);   // they can log in and Accept – answered exactly like success
        } catch (RuntimeException e) {
            undoMark(fingerprint);   // nothing was made: the link works for another try
            throw e;
        }
    }

    private void undoMark(byte[] fingerprint) {
        ownTransaction.executeWithoutResult(_ -> invitationRepository.clearAccountRequested(fingerprint));
    }
}

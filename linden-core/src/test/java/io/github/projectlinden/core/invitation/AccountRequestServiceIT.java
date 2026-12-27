package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.account.AccountProvisioningUnavailableException;
import io.github.projectlinden.core.account.EmailAddress;
import io.github.projectlinden.core.account.FakeAccountProvisioning;
import io.github.projectlinden.core.account.FakeAccountProvisioning.Behaviour;
import io.github.projectlinden.core.circle.CircleService;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * A new person asks for an account through an invitation (SEC-002 pull request 3, ADR-0010, ADR-0012): the link is
 * marked, the account is created – and nothing else. No membership, no second account through the same link, and
 * the same quiet outcome whether the email is new or already has an account.
 * <p>
 * Runs without a test transaction: every step commits on its own, like real requests – the mark must already be
 * visible to everyone while Keycloak is being asked.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, CircleService.class, InvitationService.class, AccountRequestService.class,
        FakeAccountProvisioning.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AccountRequestServiceIT {

    private static final UUID OWNER_ID = UUID.fromString("3a5c7e9b-1d3f-4a5c-8e7b-9d1f3a5c7e9b");
    private static final EmailAddress NEWCOMER = new EmailAddress("newcomer@example.com");
    private static final EmailAddress SOMEONE_ELSE = new EmailAddress("someone-else@example.com");
    private static final byte[] PAYLOAD = {0, 70, 97, 109};

    @Autowired
    private AccountRequestService accountRequestService;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private CircleService circleService;

    @Autowired
    private FakeAccountProvisioning accounts;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID circleId;
    private NewInvitation invitation;

    @BeforeEach
    void ownerHasACircleAndAnInvitation() {
        accounts.reset();
        jdbcTemplate.update("INSERT INTO app_user (id) VALUES (?) ON CONFLICT DO NOTHING", OWNER_ID);
        circleId = circleService.createCircle(OWNER_ID, UUID.randomUUID(), PAYLOAD).circle().getId();
        invitation = invitationService.createInvitation(circleId, OWNER_ID);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM circle WHERE id = ?", circleId);   // invitations and members go by cascade
        jdbcTemplate.update("DELETE FROM app_user WHERE id = ?", OWNER_ID);
    }

    @Test
    @DisplayName("a new person asks for an account → the account is created and the link marked – but nobody joins (ADR-0010)")
    void requestAccount_createsTheAccount_marksTheLink_andAddsNoMember() {
        // when
        accountRequestService.requestAccount(invitation.token().value(), NEWCOMER);

        // then
        assertThat(accounts.created()).containsExactly(NEWCOMER);
        assertThat(accountRequestedAt(invitation)).isNotNull();
        assertThat(memberIds()).as("only the owner – joining needs Accept by a logged-in person").containsExactly(OWNER_ID);
    }

    @Test
    @DisplayName("the mark is committed before Keycloak is asked – a second request at that moment can't create a second account")
    void requestAccount_theMarkIsVisibleToEveryoneWhileTheAccountIsBeingCreated() {
        // given
        AtomicReference<@Nullable Timestamp> seenFromOutside = new AtomicReference<>();
        accounts.duringCall(() -> seenFromOutside.set(accountRequestedAt(invitation)));

        // when
        accountRequestService.requestAccount(invitation.token().value(), NEWCOMER);

        // then
        assertThat(seenFromOutside.get()).isNotNull();
    }

    @Test
    @DisplayName("a second request through the same link → the same quiet outcome, nothing created (SEC-002 8.3)")
    void requestAccount_twiceThroughTheSameLink_createsOnlyOneAccount() {
        // given
        accountRequestService.requestAccount(invitation.token().value(), NEWCOMER);

        // when
        assertThatNoException().isThrownBy(
                () -> accountRequestService.requestAccount(invitation.token().value(), SOMEONE_ELSE));

        // then
        assertThat(accounts.calls()).containsExactly(NEWCOMER);
    }

    @Test
    @DisplayName("the email already has an account → the same quiet outcome as success, and the link is free again (SEC-002 10.6)")
    void requestAccount_forAnExistingAccount_answersLikeSuccess_andUndoesTheMark() {
        // given
        accounts.behave(Behaviour.ALREADY_EXISTS);

        // when
        assertThatNoException().isThrownBy(
                () -> accountRequestService.requestAccount(invitation.token().value(), NEWCOMER));

        // then
        assertThat(accounts.created()).isEmpty();
        assertThat(accountRequestedAt(invitation)).isNull();
    }

    @Test
    @DisplayName("Keycloak can't be reached → 'try again', the mark is undone, and the next try works (SEC-002 10.2)")
    void requestAccount_whileKeycloakIsDown_undoesTheMark_soTheLinkWorksAgain() {
        // given
        accounts.behave(Behaviour.UNAVAILABLE);

        // when
        assertThatExceptionOfType(AccountProvisioningUnavailableException.class)
                .isThrownBy(() -> accountRequestService.requestAccount(invitation.token().value(), NEWCOMER));

        // then
        assertThat(accountRequestedAt(invitation)).isNull();
        assertThat(accounts.created()).isEmpty();

        // and the link works on the next try
        accounts.behave(Behaviour.WORKS);
        accountRequestService.requestAccount(invitation.token().value(), NEWCOMER);
        assertThat(accounts.created()).containsExactly(NEWCOMER);
    }

    @Test
    @DisplayName("malformed, unknown, cancelled, expired and used links all get the same 'not found' – and Keycloak is never asked")
    void requestAccount_throughALinkThatDoesNotWork_isNotFound_andCreatesNothing() {
        // given
        NewInvitation cancelled = invitationService.createInvitation(circleId, OWNER_ID);
        invitationService.cancelInvitation(circleId, cancelled.id(), OWNER_ID);
        NewInvitation expired = invitationService.createInvitation(circleId, OWNER_ID);
        jdbcTemplate.update("""
                UPDATE invitation
                SET created_at = now() - interval '4 days', expires_at = now() - interval '1 day'
                WHERE id = ?""", expired.id());
        NewInvitation used = invitationService.createInvitation(circleId, OWNER_ID);
        jdbcTemplate.update("UPDATE invitation SET used_at = now() WHERE id = ?", used.id());

        // when / then
        for (String link : List.of("not-a-token", InvitationToken.generate().value(), cancelled.token().value(),
                expired.token().value(), used.token().value())) {
            assertThatExceptionOfType(InvitationNotFoundException.class)
                    .isThrownBy(() -> accountRequestService.requestAccount(link, NEWCOMER));
        }
        assertThat(accounts.calls()).isEmpty();
    }

    private @Nullable Timestamp accountRequestedAt(NewInvitation which) {
        return jdbcTemplate.queryForObject(
                "SELECT account_requested_at FROM invitation WHERE id = ?", Timestamp.class, which.id());
    }

    private List<UUID> memberIds() {
        return jdbcTemplate.queryForList("SELECT user_id FROM circle_member WHERE circle_id = ?", UUID.class, circleId);
    }
}

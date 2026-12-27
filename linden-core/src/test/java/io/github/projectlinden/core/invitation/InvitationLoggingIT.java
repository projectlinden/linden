package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.circle.AlreadyMemberException;
import io.github.projectlinden.core.circle.CircleMember;
import io.github.projectlinden.core.circle.CircleMemberRepository;
import io.github.projectlinden.core.circle.CircleRole;
import io.github.projectlinden.core.circle.CircleService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * An invitation token is a working key to a circle – it must never reach a log line, on any path, not even at DEBUG
 * (SEC-002). Our packages run at DEBUG here, so a debug line that leaks it turns this test red.
 */
@DataJpaTest(properties = "logging.level.io.github.projectlinden=DEBUG")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, CircleService.class, InvitationService.class})
@ExtendWith(OutputCaptureExtension.class)
class InvitationLoggingIT {

    private static final UUID OWNER_ID = UUID.fromString("2f4a6c8e-0b1d-4e3f-9a5c-7e9b1d3f5a7c");
    private static final UUID MEMBER_ID = UUID.fromString("6c8e0a2b-4d6f-4a1c-8e3b-5d7f9a1c3e5b");
    private static final UUID STRANGER_ID = UUID.fromString("9e1b3d5f-7a2c-4b4d-a6e8-0c2e4a6c8e0f");
    private static final byte[] PAYLOAD = {0, 70, 97, 109};

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private CircleService circleService;

    @Autowired
    private CircleMemberRepository circleMemberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("accept on every path – malformed, unknown, already a member, success, used → token and fingerprint never logged")
    void acceptInvitation_onEveryPath_neverLogsTheTokenOrItsFingerprint(CapturedOutput output) {
        // given – a circle with an owner and a member, and one open invitation
        for (UUID userId : List.of(OWNER_ID, MEMBER_ID, STRANGER_ID)) {
            jdbcTemplate.update("INSERT INTO app_user (id) VALUES (?) ON CONFLICT DO NOTHING", userId);
        }
        UUID circleId = circleService.createCircle(OWNER_ID, UUID.randomUUID(), PAYLOAD).circle().getId();
        circleMemberRepository.save(new CircleMember(circleId, MEMBER_ID, CircleRole.MEMBER));
        InvitationToken invitationToken = invitationService.createInvitation(circleId, OWNER_ID).token();
        String token = invitationToken.value();
        String malformed = token.substring(0, 42) + "!";   // a real token with one wrong character
        String unknown = InvitationToken.generate().value();
        byte[] fingerprint = invitationToken.fingerprint();

        // control – proves this test really sees DEBUG lines from our packages
        LoggerFactory.getLogger(InvitationLoggingIT.class).debug("log-capture-control");

        // when – every path once
        assertThatExceptionOfType(InvitationNotFoundException.class)
                .isThrownBy(() -> invitationService.acceptInvitation(malformed, null, STRANGER_ID));
        assertThatExceptionOfType(InvitationNotFoundException.class)
                .isThrownBy(() -> invitationService.acceptInvitation(unknown, null, STRANGER_ID));
        assertThatExceptionOfType(AlreadyMemberException.class)
                .isThrownBy(() -> invitationService.acceptInvitation(token, null, MEMBER_ID));
        invitationService.acceptInvitation(token, null, STRANGER_ID);
        assertThatExceptionOfType(InvitationNotFoundException.class)
                .isThrownBy(() -> invitationService.acceptInvitation(token, null, UUID.randomUUID()));

        // then – plain text search, like grep -F
        assertThat(output.getAll()).contains("log-capture-control");
        assertThat(output.getAll())
                .doesNotContain(token)
                .doesNotContain(malformed)
                .doesNotContain(unknown)
                .doesNotContainIgnoringCase(HexFormat.of().formatHex(fingerprint))
                .doesNotContain(Base64.getEncoder().encodeToString(fingerprint));
    }
}

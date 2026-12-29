package io.github.projectlinden.keycloak.authenticator;

import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationProcessor;
import org.keycloak.authentication.FlowStatus;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserSessionModel;
import org.keycloak.models.utils.KeycloakModelUtils;

/**
 * A different person after an unfinished logout (found 2026-12-29, agreed with the security chat): Anna's logout never
 * reached Keycloak, so her session is still tied to this browser. When Bob has proven who he is, Keycloak would attach
 * his login to Anna's session and refuse (different_user_authenticated). So we end Anna's session first – only that
 * one, only after a real success, and only when it is someone else (compared by id, never by email).
 *
 * <p>Not AuthenticationManager.backchannelLogout: it also removes the browser's login session, which shares the id
 * and holds Bob's login in progress. removeUserSession ends only Anna's session and its tokens.
 */
final class EarlierSession {

    private static final Logger LOG = Logger.getLogger(EarlierSession.class);

    private EarlierSession() {
    }

    static void endIfSomeoneElse(AuthenticationFlowContext context) {
        UserModel newPerson = context.getUser();
        if (!succeeded(context) || newPerson == null) {
            return; // a failure, a cancel or a page in between ends nothing
        }
        String realmId = context.getRealm().getId();
        String browserSessionId = context.getAuthenticationSession().getParentSession().getId();
        String newPersonId = newPerson.getId();
        // Its own transaction, saved before Keycloak creates the new session: Keycloak 26 writes a request's session
        // changes together at the end, and a removal plus a new session with the same id (the browser's) becomes one
        // "update" that changes the user – which it refuses. Read and removal both happen inside, so this request
        // never holds a copy of the earlier session.
        boolean ended = KeycloakModelUtils.runJobInTransactionWithResult(
                context.getSession().getKeycloakSessionFactory(), inner -> {
                    RealmModel realm = inner.realms().getRealm(realmId);
                    inner.getContext().setRealm(realm);
                    UserSessionModel earlier = inner.sessions().getUserSession(realm, browserSessionId);
                    if (earlier == null || earlier.getUser() == null || earlier.getUser().getId().equals(newPersonId)) {
                        return false; // nobody before, or the same person again
                    }
                    inner.sessions().removeUserSession(realm, earlier);
                    return true;
                });
        if (ended) {
            LOG.info("an earlier session in this browser was ended"); // no ids, no emails (rule E)
        }
    }

    private static boolean succeeded(AuthenticationFlowContext context) {
        return context instanceof AuthenticationProcessor.Result result && result.getStatus() == FlowStatus.SUCCESS;
    }
}

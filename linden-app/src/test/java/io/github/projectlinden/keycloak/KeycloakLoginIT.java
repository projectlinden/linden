package io.github.projectlinden.keycloak;

import io.github.projectlinden.core.account.EmailAddress;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestWatcher;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The login, end to end, against a real Keycloak with our plugin and the real realm file – and a real mail catcher
 * (Mailpit), so a code really travels by email (ADR-0012; the security chat's conditions, 2026-12-24).
 *
 * <p>Each test drives a "browser" of its own: plain HTTP with its own cookies, following Keycloak's pages and forms
 * the way a person would. The passkey itself can't be made here – that needs a phone (the manual check on every
 * Keycloak upgrade, {@code docs/local-setup.md}); a fake answer can.
 */
class KeycloakLoginIT {


    private static final Path COMPOSE_FILE = Path.of("../docker-compose.yml");
    private static final Path REALM_FILE = Path.of("../keycloak/realm/app-realm.json");
    private static final Path PLUGIN_JAR = Path.of("../linden-keycloak/target/keycloak-providers/linden-keycloak.jar");
    // Obviously fake on purpose – gitleaks
    private static final String CODE_KEY = Base64.getEncoder()
            .encodeToString("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));
    private static final String SECRET = "fake-client-secret-000";
    private static final String REDIRECT_URI = "http://localhost:5173/auth/callback";
    private static final Pattern CODE_IN_SUBJECT = Pattern.compile("^(\\d{3}) (\\d{3}) ");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String EARLIER_SESSION_ENDED = "an earlier session in this browser was ended";
    private static final Pattern UUID_PATTERN =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    /**
     * When a test fails, Keycloak's warnings and errors go below the failure – the container's own log is thrown away
     * with it, and a 500 or 400 says nothing. Nothing is printed when the tests are green. Only test data can appear:
     * fake accounts ({@code example.com}), fake keys and the test network's addresses.
     */
    @RegisterExtension
    static final TestWatcher KEYCLOAKS_LOG_ON_FAILURE = new TestWatcher() {
        @Override
        public void testFailed(ExtensionContext test, Throwable cause) {
            if (keycloak != null && keycloak.isRunning()) {
                System.out.println("----- Keycloak's warnings and errors (" + test.getDisplayName() + ") -----\n"
                        + warningsAndErrors(keycloak.getLogs()));
            }
        }
    };

    private static Network network;
    private static GenericContainer<?> mailpit;
    private static GenericContainer<?> keycloak;
    private static String baseUrl;
    private static String mailpitUrl;
    private static KeycloakAccountProvisioning provisioning;

    @BeforeAll
    static void startKeycloakAndMailpit() throws IOException {
        assertThat(Files.exists(PLUGIN_JAR))
                .as("the plugin jar is missing – build linden-keycloak first (./mvnw -pl linden-keycloak package)")
                .isTrue();
        network = Network.newNetwork();
        mailpit = new GenericContainer<>(DockerImageName.parse(imageFromCompose("axllent/mailpit:")))
                .withNetwork(network)
                .withNetworkAliases("mailpit")
                .withExposedPorts(8025)
                .waitingFor(Wait.forHttp("/api/v1/messages").forPort(8025));
        mailpit.start();
        keycloak = new GenericContainer<>(DockerImageName.parse(imageFromCompose("quay.io/keycloak/keycloak:")))
                .withNetwork(network)
                .withCommand("start-dev", "--import-realm")
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "test-admin")
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "fake-admin-password-000")
                .withEnv("LINDEN_ACCOUNTS_CLIENT_SECRET", SECRET)
                .withEnv("KC_SPI_AUTHENTICATOR__PASSKEY_OR_CODE__CODE_KEY", CODE_KEY)
                .withEnv("LINDEN_SMTP_HOST", "mailpit")
                .withEnv("LINDEN_SMTP_PORT", "1025")
                .withEnv("LINDEN_SMTP_FROM", "login@example.org")
                .withEnv("LINDEN_PASSKEY_RP_ID", "localhost")
                .withEnv("LINDEN_APP_URL", "http://localhost:5173")
                .withCopyFileToContainer(MountableFile.forHostPath(PLUGIN_JAR), "/opt/keycloak/providers/linden-keycloak.jar")
                .withCopyFileToContainer(MountableFile.forHostPath(REALM_FILE), "/opt/keycloak/data/import/app-realm.json")
                .withExposedPorts(8080)
                .waitingFor(Wait.forHttp("/realms/app").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)));
        keycloak.start();
        baseUrl = "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(8080);
        mailpitUrl = "http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025);
        provisioning = new KeycloakAccountProvisioning(RestClient.builder(), new KeycloakAdminSettings(
                URI.create(baseUrl + "/realms/app"), "accounts", SECRET, Duration.ofSeconds(2), Duration.ofSeconds(10)));
    }

    @AfterAll
    static void stopEverything() {
        if (keycloak != null) {
            keycloak.stop();
        }
        if (mailpit != null) {
            mailpit.stop();
        }
        if (network != null) {
            network.close();
        }
    }

    // --- The first page ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a login starts on our passkey page, sent with script-src 'self' (ADR-0012, security chat, condition d)")
    void login_startsOnThePasskeyPage_underAStrictContentSecurityPolicy() throws Exception {
        Browser browser = new Browser();

        HttpResponse<String> page = browser.startLogin("");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("/js/passkey.js").contains("name=\"action\" value=\"code\"");
        assertThat(page.headers().firstValue("Content-Security-Policy")).hasValueSatisfying(
                policy -> assertThat(policy).contains("script-src 'self'"));
    }

    @Test
    @DisplayName("Keycloak adds no inline script after a form post – our theme leaves it no place to (strict CSP)")
    void afterAFormPost_thePageHoldsNoInlineScript() throws Exception {
        Browser browser = new Browser();

        HttpResponse<String> addressStep = browser.useCodeInstead(browser.startLogin(""));

        assertThat(addressStep.body()).contains("id=\"address\"").doesNotContainIgnoringCase("replaceState")
                .doesNotContain("<SCRIPT>");
    }

    // --- The passkey ------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a fake passkey answer is refused, and nobody is logged in (security chat, condition c)")
    void aFakePasskeyAnswer_isRefused_andNobodyIsLoggedIn() throws Exception {
        // given – a real account, and an answer that names it but carries a made-up signature
        String userId = createAccount("fake-passkey@example.com");
        Browser browser = new Browser();
        HttpResponse<String> passkeyPage = browser.startLogin("");

        // when
        Map<String, String> answer = new LinkedHashMap<>();
        answer.put("action", "passkey");
        answer.put("credentialId", base64Url("fake-credential-000".getBytes(StandardCharsets.UTF_8)));
        answer.put("clientDataJSON", base64Url("{}".getBytes(StandardCharsets.UTF_8)));
        answer.put("authenticatorData", base64Url(new byte[37]));
        answer.put("signature", base64Url("fake-signature-000".getBytes(StandardCharsets.UTF_8)));
        answer.put("userHandle", base64Url(userId.getBytes(StandardCharsets.UTF_8)));
        answer.put("error", "");
        HttpResponse<String> after = browser.post(formAction(passkeyPage.body(), "<form id=\"webauth\""), answer);

        // then – the passkey page again with the one failure text; no way back to the app with a login code
        assertThat(after.statusCode()).isEqualTo(200);
        assertThat(after.body()).contains("That didn’t work. Try again, or get a code by email.").contains("Try again");
        assertThat(after.headers().firstValue("Location")).isEmpty();
    }

    // --- The code ---------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a code from the email logs in – end to end, through a real mail server")
    void aCodeFromTheEmail_logsIn() throws Exception {
        createAccount("code-login@example.com");
        Browser browser = new Browser();

        String loginCode = browser.logInWithACode("code-login@example.com");

        assertThat(browser.tokensFor(loginCode).path("access_token").asString()).isNotBlank();
    }

    @Test
    @DisplayName("an address without an account gets the same code page – and no email (rule E)")
    void anAddressWithoutAnAccount_getsTheSamePage_andNoEmail() throws Exception {
        Browser browser = new Browser();

        HttpResponse<String> codeStep = browser.sendCode(
                browser.useCodeInstead(browser.startLogin("")), "nobody-here@example.com");

        assertThat(codeStep.body()).contains("nobody-here@example.com").contains("name=\"code\"");
        Thread.sleep(3_000); // the email would be sent on its own thread – give it time to show that it doesn't
        assertThat(emailsTo("nobody-here@example.com")).isEmpty();
    }

    @Test
    @DisplayName("with an address from the app (joining) the code step is limited exactly as always – 3 codes an hour")
    void theJoiningPath_sendsAtMostThreeCodesAnHour() throws Exception {
        // given – the login starts with the address, as the join flow sends it
        createAccount("joining@example.com");
        Browser browser = new Browser();
        HttpResponse<String> page = browser.startLogin("&login_hint=" + encode("joining@example.com"));
        assertThat(page.body()).contains("value=\"joining@example.com\"").doesNotContain("passkey.js");

        // when – four codes asked for, each from the address step again
        for (int send = 1; send <= 4; send++) {
            page = browser.sendCode(page, "joining@example.com");
            if (send < 4) {
                page = browser.post(formAction(page.body(), "value=\"change\""), Map.of("action", "change"));
            }
        }

        // then – three emails, and the fourth time the limit text instead of a code
        Thread.sleep(3_000);
        assertThat(emailsTo("joining@example.com")).hasSize(3);
        assertThat(page.body()).contains("You’ve asked for a few codes already. Try again in an hour.");
    }

    @Test
    @DisplayName("the 4th code request in an hour: the same limit page with or without an account, and no email (rule E)")
    void anAddressWithoutAnAccount_getsTheSameLimitPage_onTheFourthRequest() throws Exception {
        // given – one address with an account, one without
        createAccount("limit-known@example.com");

        // when – four codes asked for each, the same way
        String known = fourthCodeRequest("limit-known@example.com");
        String unknown = fourthCodeRequest("limit-unknown@example.com");

        // then – the same page, word for word (only the address and the login's own address differ), and no email for
        // the address without an account – a stranger asking four times learns nothing (security chat, 2026-12-29)
        assertThat(unknown).contains("You’ve asked for a few codes already. Try again in an hour.");
        assertThat(comparable(unknown, "limit-unknown@example.com"))
                .isEqualTo(comparable(known, "limit-known@example.com"));
        Thread.sleep(3_000); // emails go out on their own thread – give them time to show that none does
        assertThat(emailsTo("limit-unknown@example.com")).isEmpty();
    }

    /** Asks for a code four times in a row from a fresh browser, as the join flow does – returns the 4th page. */
    private static String fourthCodeRequest(String address) throws Exception {
        Browser browser = new Browser();
        HttpResponse<String> page = browser.startLogin("&login_hint=" + encode(address));
        for (int send = 1; send <= 4; send++) {
            page = browser.sendCode(page, address);
            if (send < 4) {
                page = browser.post(formAction(page.body(), "value=\"change\""), Map.of("action", "change"));
            }
        }
        return page.body();
    }

    /** A page with what must differ taken out: the typed address and the login's own form addresses. */
    /**
     * The passkey page without what differs on every request – its challenge and the login session in its form
     * addresses – so two pages can be compared whole.
     */
    private static String withoutChallengeOrAddress(String page) {
        return page.replaceAll("data-challenge=\"[^\"]*\"", "data-challenge=\"\"")
                .replaceAll("action=\"[^\"]*\"", "action=\"\"");
    }

    /**
     * The WARN and ERROR lines of a log, each with the stack trace lines that follow it – the last 200 lines at most.
     */
    static String warningsAndErrors(String log) {
        List<String> kept = new ArrayList<>();
        boolean inAProblem = false;
        for (String line : log.split("\\R")) {
            boolean stackLine = line.startsWith("\t") || line.startsWith("Caused by:");
            if (line.contains(" WARN ") || line.contains(" ERROR ")) {
                inAProblem = true;
                kept.add(line);
            } else if (inAProblem && stackLine) {
                kept.add(line);
            } else {
                inAProblem = false;
            }
        }
        return String.join("\n", kept.subList(Math.max(0, kept.size() - 200), kept.size()));
    }

    private static String comparable(String page, String address) {
        return page.replace(address, "ADDRESS").replaceAll("action=\"[^\"]*\"", "action=\"\"");
    }

    // --- prompt=login -----------------------------------------------------------------------------------------------

    @Test
    @DisplayName("prompt=login shows the passkey page despite a session, and the new login has a new auth_time")
    void promptLogin_asksAgain_andTheNewLoginHasANewAuthTime() throws Exception {
        // given – logged in once; without prompt=login Keycloak's session cookie answers straight away
        createAccount("prompt-login@example.com");
        Browser browser = new Browser();
        long firstAuthTime = authTime(browser.tokensFor(browser.logInWithACode("prompt-login@example.com")));
        assertThat(browser.startLogin("").statusCode()).as("the session answers without a page").isEqualTo(302);
        Thread.sleep(1_100); // auth_time counts whole seconds

        // when – the app asks for a fresh login (SEC-007, SEC-018)
        HttpResponse<String> page = browser.startLogin("&prompt=login");

        // then – the passkey page, not the session; and the login done there is a new one
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("/js/passkey.js");
        // rule E: the account the session cookie named is gone – the page is the one a fresh browser gets, with no
        // address and no passkeys to pick from (passkey.js always asks the phone with an empty allowCredentials list)
        assertThat(page.body()).as("the logged-in address").doesNotContain("prompt-login@example.com");
        assertThat(withoutChallengeOrAddress(page.body()))
                .as("the page after prompt=login, compared with a fresh browser's")
                .isEqualTo(withoutChallengeOrAddress(new Browser().startLogin("").body()));
        long secondAuthTime = authTime(browser.tokensFor(browser.logInWithACode("prompt-login@example.com", page)));
        assertThat(secondAuthTime).isGreaterThan(firstAuthTime);
    }

    @Test
    @DisplayName("a login older than max_age asks again too – the page a fresh browser gets, naming nobody")
    void maxAgeExceeded_asksAgain_withThePageAFreshBrowserGets() throws Exception {
        // given – logged in; then longer ago than the max_age the app asks for (security chat, 2027-01-01)
        createAccount("max-age@example.com");
        Browser browser = new Browser();
        browser.tokensFor(browser.logInWithACode("max-age@example.com"));
        Thread.sleep(2_100); // auth_time counts whole seconds

        // when
        HttpResponse<String> page = browser.startLogin("&max_age=1");

        // then – the same check as prompt=login (Keycloak's requireReauthentication): nobody selected, the fresh page
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).as("the logged-in address").doesNotContain("max-age@example.com");
        assertThat(withoutChallengeOrAddress(page.body()))
                .as("the page after max_age, compared with a fresh browser's")
                .isEqualTo(withoutChallengeOrAddress(new Browser().startLogin("").body()));
    }

    // --- A different person after an unfinished logout (bug found 2026-12-29) -----------------------------------------

    @Test
    @DisplayName("after an unfinished logout, a different person gets in on the same browser – and the earlier session is gone")
    void aDifferentPersonAfterAnUnfinishedLogout_getsIn_andTheEarlierSessionIsGone() throws Exception {
        // given – Anna logged in, and her logout never reached Keycloak: her session is still tied to this browser
        createAccount("anna-shared@example.com");
        String bobId = createAccount("bob-shared@example.com");
        Browser tablet = new Browser();
        JsonNode anna = tablet.tokensFor(tablet.logInWithACode("anna-shared@example.com"));
        long annaStarted = startOfSession(sessionIdOf(anna));
        Thread.sleep(1_100); // a session's start counts whole seconds

        // when – Bob logs in on the same browser; the app asks for a fresh login after an unfinished logout (SEC-007)
        JsonNode bob = tablet.tokensFor(tablet.logInWithACode("bob-shared@example.com", tablet.startLogin("&prompt=login")));

        // then (a) – Anna's session is gone: her refresh token is refused
        assertThat(refresh(anna.path("refresh_token").asString()).statusCode()).isEqualTo(400);
        // (b) – Bob's tokens are Bob's, and his refresh token works
        assertThat(claim(bob, "access_token", "sub")).isEqualTo(bobId);
        assertThat(refresh(bob.path("refresh_token").asString()).statusCode()).isEqualTo(200);
        // (c) – Keycloak reuses the browser's session id, so the id can't differ: the session behind it is Bob's, new
        String sessionId = sessionIdOf(bob);
        assertThat(sessionsOf(bobId)).extracting(session -> session.path("id").asString()).containsExactly(sessionId);
        assertThat(startOfSession(sessionId)).isGreaterThan(annaStarted);

        // (d) – the browser re-sends Anna's first logout (e.g. after a 502): it must not log Bob out
        tablet.post(baseUrl + "/realms/app/protocol/openid-connect/logout", Map.of(
                "client_id", "web",
                "id_token_hint", anna.path("id_token").asString(),
                "post_logout_redirect_uri", "http://localhost:5173/"));
        assertThat(refresh(bob.path("refresh_token").asString()).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("after an unfinished logout, the same person logs in again and keeps their session")
    void theSamePersonAfterAnUnfinishedLogout_logsIn_andKeepsTheirSession() throws Exception {
        // given
        createAccount("anna-again@example.com");
        Browser browser = new Browser();
        JsonNode first = browser.tokensFor(browser.logInWithACode("anna-again@example.com"));

        // when
        JsonNode second = browser.tokensFor(
                browser.logInWithACode("anna-again@example.com", browser.startLogin("&prompt=login")));

        // then – nothing was ended: the same session, and the first refresh token still works
        assertThat(sessionIdOf(second)).isEqualTo(sessionIdOf(first));
        assertThat(refresh(first.path("refresh_token").asString()).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("a wrong code ends nothing – the earlier person's session stays (security chat, condition 1)")
    void aWrongCode_leavesTheEarlierSessionAlone() throws Exception {
        // given – Anna's session on this browser; Bob reaches the code step
        createAccount("anna-wrong@example.com");
        createAccount("bob-wrong@example.com");
        Browser tablet = new Browser();
        JsonNode anna = tablet.tokensFor(tablet.logInWithACode("anna-wrong@example.com"));
        int emailsBefore = emailsTo("bob-wrong@example.com").size();
        HttpResponse<String> codeStep = tablet.sendCode(
                tablet.useCodeInstead(tablet.startLogin("&prompt=login")), "bob-wrong@example.com");
        String realCode = waitForANewCode("bob-wrong@example.com", emailsBefore);

        // when – a wrong code
        HttpResponse<String> answer = tablet.answerCode(codeStep, realCode.equals("000000") ? "111111" : "000000");

        // then – still on the code page, and Anna's session untouched
        assertThat(answer.headers().firstValue("Location")).isEmpty();
        assertThat(refresh(anna.path("refresh_token").asString()).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("ending an earlier session logs one line – no ids, no emails (security chat, condition 5)")
    void endingAnEarlierSession_logsOneLine_withoutIdsOrEmails() throws Exception {
        // given
        createAccount("anna-log@example.com");
        createAccount("bob-log@example.com");
        Browser tablet = new Browser();
        tablet.tokensFor(tablet.logInWithACode("anna-log@example.com"));
        int linesBefore = earlierSessionLogLines().size();

        // when
        tablet.tokensFor(tablet.logInWithACode("bob-log@example.com", tablet.startLogin("&prompt=login")));

        // then
        List<String> lines = earlierSessionLogLines();
        assertThat(lines).hasSize(linesBefore + 1);
        assertThat(lines.getLast()).doesNotContain("@").doesNotContainPattern(UUID_PATTERN);
    }

    // --- helpers ----------------------------------------------------------------------------------------------------

    /**
     * One person's browser: its own cookies, no automatic redirects – each step is a page we look at.
     *
     * <p>The cookies are kept by hand: Java's {@code CookieManager} refuses cookies for a host without a dot, and
     * Testcontainers' Keycloak runs on {@code localhost}. Every cookie Keycloak sets goes back with every request –
     * one host, one realm, so its path and domain don't matter here.
     */
    private static final class Browser {

        private final HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        private final Map<String, String> cookies = new LinkedHashMap<>();
        private final String verifier = randomVerifier();

        HttpResponse<String> startLogin(String extraParameters) throws Exception {
            return get(baseUrl + "/realms/app/protocol/openid-connect/auth?client_id=web&response_type=code"
                    + "&scope=openid&redirect_uri=" + encode(REDIRECT_URI)
                    + "&code_challenge=" + challengeFor(verifier) + "&code_challenge_method=S256" + extraParameters);
        }

        HttpResponse<String> useCodeInstead(HttpResponse<String> passkeyPage) throws Exception {
            return post(formAction(passkeyPage.body(), "value=\"code\""), Map.of("action", "code"));
        }

        HttpResponse<String> sendCode(HttpResponse<String> addressStep, String address) throws Exception {
            return post(formAction(addressStep.body(), "id=\"email-code-form\""),
                    Map.of("action", "send", "address", address));
        }

        /**
         * The whole way in by code, from a fresh start. Returns the login code Keycloak sends back to the app.
         */
        String logInWithACode(String address) throws Exception {
            return logInWithACode(address, startLogin(""));
        }

        /**
         * The whole way in by code, from a passkey page that is already open.
         */
        String logInWithACode(String address, HttpResponse<String> passkeyPage) throws Exception {
            int emailsBefore = emailsTo(address).size();
            HttpResponse<String> codeStep = sendCode(useCodeInstead(passkeyPage), address);
            String code = waitForANewCode(address, emailsBefore);
            return loginCodeFrom(answerCode(codeStep, code));
        }

        HttpResponse<String> answerCode(HttpResponse<String> codeStep, String code) throws Exception {
            return post(formAction(codeStep.body(), "id=\"email-code-form\""), Map.of("action", "check", "code", code));
        }

        /**
         * Follows Keycloak's own redirects until it sends the browser back to the app with a login code.
         */
        private String loginCodeFrom(HttpResponse<String> response) throws Exception {
            HttpResponse<String> current = response;
            for (int hop = 0; hop < 5; hop++) {
                HttpResponse<String> page = current; // the lambda below needs a variable that never changes
                String location = page.headers().firstValue("Location")
                        .orElseThrow(() -> new AssertionError("no redirect – still on a page:\n" + page.body()));
                if (location.startsWith(REDIRECT_URI)) {
                    Matcher code = Pattern.compile("[?&]code=([^&]+)").matcher(location);
                    assertThat(code.find()).as("a login code in " + REDIRECT_URI).isTrue();
                    return code.group(1);
                }
                current = get(location);
            }
            throw new AssertionError("Keycloak never sent the browser back to the app");
        }

        JsonNode tokensFor(String loginCode) throws Exception {
            HttpResponse<String> tokens = post(baseUrl + "/realms/app/protocol/openid-connect/token", Map.of(
                    "grant_type", "authorization_code", "client_id", "web", "code", loginCode,
                    "redirect_uri", REDIRECT_URI, "code_verifier", verifier));
            assertThat(tokens.statusCode()).as(tokens.body()).isEqualTo(200);
            return JSON.readTree(tokens.body());
        }

        HttpResponse<String> get(String url) throws Exception {
            return send(request(url).GET());
        }

        HttpResponse<String> post(String url, Map<String, String> form) throws Exception {
            StringBuilder body = new StringBuilder();
            form.forEach((name, value) -> body.append(body.isEmpty() ? "" : "&")
                    .append(encode(name)).append('=').append(encode(value)));
            return send(request(url)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())));
        }

        private HttpRequest.Builder request(String url) {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(absolute(url)));
            if (!cookies.isEmpty()) {
                StringBuilder header = new StringBuilder();
                cookies.forEach((name, value) -> header.append(header.isEmpty() ? "" : "; ")
                        .append(name).append('=').append(value));
                request.header("Cookie", header.toString());
            }
            return request;
        }

        private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
            HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
            for (String setCookie : response.headers().allValues("Set-Cookie")) {
                String nameAndValue = setCookie.split(";", 2)[0];
                int equals = nameAndValue.indexOf('=');
                String name = nameAndValue.substring(0, equals).strip();
                String value = nameAndValue.substring(equals + 1).strip();
                boolean deleted = value.isEmpty() || setCookie.toLowerCase(java.util.Locale.ROOT).contains("max-age=0");
                if (deleted) {
                    cookies.remove(name);
                } else {
                    cookies.put(name, value);
                }
            }
            return response;
        }

        private static String absolute(String url) {
            return url.startsWith("/") ? baseUrl + url : url;
        }
    }

    /**
     * The action address of the form that holds {@code marker} – a form's id or the value of one of its buttons, never a
     * class name, so a change of look can't break the test (test rule 5).
     */
    private static String formAction(String html, String marker) {
        int start = html.indexOf(marker);
        assertThat(start).as("a form with " + marker + " on the page").isNotNegative();
        int formStart = html.lastIndexOf("<form", start);
        Matcher action = Pattern.compile("action=\"([^\"]+)\"").matcher(html.substring(formStart));
        assertThat(action.find()).as("the form's action").isTrue();
        return action.group(1).replace("&amp;", "&");
    }

    private static String waitForANewCode(String address, int emailsBefore) throws Exception {
        for (int attempt = 0; attempt < 50; attempt++) {
            List<JsonNode> emails = emailsTo(address);
            if (emails.size() > emailsBefore) {
                Matcher code = CODE_IN_SUBJECT.matcher(emails.getFirst().path("Subject").asString());
                assertThat(code.find()).as("the code at the start of the subject").isTrue();
                return code.group(1) + code.group(2);
            }
            Thread.sleep(200);
        }
        throw new AssertionError("no code email reached Mailpit for " + address);
    }

    /**
     * The emails Mailpit caught for one address, newest first.
     */
    private static List<JsonNode> emailsTo(String address) throws Exception {
        HttpResponse<String> list = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(mailpitUrl + "/api/v1/messages?limit=200")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        List<JsonNode> emails = new ArrayList<>();
        for (JsonNode email : JSON.readTree(list.body()).path("messages")) {
            for (JsonNode to : email.path("To")) {
                if (address.equalsIgnoreCase(to.path("Address").asString())) {
                    emails.add(email);
                }
            }
        }
        return emails;
    }

    /**
     * Creates the account the way the API does, and returns its Keycloak id.
     */
    private static String createAccount(String address) throws Exception {
        provisioning.createAccount(new EmailAddress(address));
        JsonNode found = admin("/users?exact=true&email=" + encode(address));
        assertThat(found.size()).as("accounts with " + address).isEqualTo(1);
        return found.get(0).path("id").asString();
    }

    /**
     * A GET on realm {@code app}'s Admin API, as the test's own master admin.
     */
    private static JsonNode admin(String path) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpResponse<String> token = client.send(HttpRequest.newBuilder(
                        URI.create(baseUrl + "/realms/master/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=password&client_id=admin-cli"
                        + "&username=test-admin&password=fake-admin-password-000"))
                .build(), HttpResponse.BodyHandlers.ofString());
        String adminToken = JSON.readTree(token.body()).path("access_token").asString();
        HttpResponse<String> answer = client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/admin/realms/app" + path))
                .header("Authorization", "Bearer " + adminToken)
                .GET()
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return JSON.readTree(answer.body());
    }

    /**
     * One person's sessions, as Keycloak's admin sees them.
     */
    private static List<JsonNode> sessionsOf(String userId) throws Exception {
        List<JsonNode> sessions = new ArrayList<>();
        admin("/users/" + userId + "/sessions").forEach(sessions::add);
        return sessions;
    }

    /**
     * When the session with this id started, in Keycloak's milliseconds – found through the client's sessions.
     */
    private static long startOfSession(String sessionId) throws Exception {
        JsonNode client = admin("/clients?clientId=web").get(0);
        for (JsonNode session : admin("/clients/" + client.path("id").asString() + "/user-sessions?max=1000")) {
            if (sessionId.equals(session.path("id").asString())) {
                return session.path("start").asLong();
            }
        }
        throw new AssertionError("no session " + sessionId);
    }

    /**
     * A refresh at the token endpoint, as the app does it – 200 while the session lives, 400 once it is gone.
     */
    private static HttpResponse<String> refresh(String refreshToken) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                        URI.create(baseUrl + "/realms/app/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=refresh_token&client_id=web&refresh_token="
                        + encode(refreshToken)))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * One claim of a token, read locally (never an online decoder) – {@code tokenName} is {@code access_token} or
     * {@code id_token}. The session id ({@code sid}) is read from the ID token: OpenID Connect puts it there.
     */
    private static String claim(JsonNode tokens, String tokenName, String name) {
        String[] parts = tokens.path(tokenName).asString().split("\\.");
        JsonNode claims = JSON.readTree(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
        assertThat(claims.has(name)).as(name + " in the " + tokenName).isTrue();
        return claims.path(name).asString();
    }

    private static String sessionIdOf(JsonNode tokens) {
        return claim(tokens, "id_token", "sid");
    }

    private static long authTime(JsonNode tokens) {
        return Long.parseLong(claim(tokens, "access_token", "auth_time"));
    }

    /**
     * Keycloak's log lines that say an earlier session was ended – the container's whole log so far.
     */
    private static List<String> earlierSessionLogLines() {
        return keycloak.getLogs().lines().filter(line -> line.contains(EARLIER_SESSION_ENDED)).toList();
    }

    private static String randomVerifier() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return base64Url(bytes);
    }

    private static String challengeFor(String verifier) {
        try {
            return base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String imageFromCompose(String imagePrefix) throws IOException {
        for (String line : Files.readAllLines(COMPOSE_FILE)) {
            String trimmed = line.strip();
            if (trimmed.startsWith("image: " + imagePrefix)) {
                return trimmed.substring("image: ".length());
            }
        }
        throw new AssertionError("docker-compose.yml names no " + imagePrefix + " image");
    }
}

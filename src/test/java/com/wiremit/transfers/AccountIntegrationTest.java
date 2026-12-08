package com.wiremit.transfers;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Customer accounts, sessions and recipients, end to end through the real security setup. */
class AccountIntegrationTest extends PostgresIntegrationTest {

    static final String PASSWORD = "correct-horse-battery";

    TestBrowser browser() {
        return new TestBrowser(mvc);
    }

    // ---------- register and sign in ----------

    @Test
    void registeringCreatesTheAccountSignsInAndStoresOnlyAnArgon2idHash() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "Alice@Example.com", PASSWORD);

        alice.perform(get("/account"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Alice Banda"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))   // stored lower-case
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        String hash = jdbc.sql("SELECT password_hash FROM customers WHERE email = 'alice@example.com'")
                .query(String.class).single();
        assertThat(hash).startsWith("$argon2id$").doesNotContain(PASSWORD);
    }

    @Test
    void registrationIsValidated() throws Exception {
        TestBrowser browser = browser().fetchCsrfToken();

        browser.postJson("/auth/register", """
                        {"fullName": " ", "email": "not-an-email", "phone": "0771234567", "password": "short"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").value("Enter your full name"))
                .andExpect(jsonPath("$.errors.email").value("Enter a valid email address"))
                .andExpect(jsonPath("$.errors.phone").value("Enter the number in international format, e.g. +263771234567"))
                .andExpect(jsonPath("$.errors.password").value("Use 12 to 128 characters"));
    }

    @Test
    void anEmailCanOnlyBeRegisteredOnceWhateverItsCase() throws Exception {
        browser().register("Alice Banda", "alice@example.com", PASSWORD);

        browser().fetchCsrfToken().postJson("/auth/register", """
                        {"fullName": "Someone Else", "email": "ALICE@example.com", "password": "another-long-password"}""")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.email").value(containsString("already exists")));
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        browser().register("Alice Banda", "alice@example.com", PASSWORD);

        browser().fetchCsrfToken().postJson("/auth/login", """
                        {"email": "alice@example.com", "password": "wrong-password-123"}""")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));
        browser().fetchCsrfToken().postJson("/auth/login", """
                        {"email": "nobody@example.com", "password": "wrong-password-123"}""")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));
    }

    @Test
    void customersWithoutAPasswordCannotSignIn() throws Exception {
        // test-data.sql customers have no password_hash: never registered for sign-in
        browser().fetchCsrfToken().postJson("/auth/login", """
                        {"email": "tendai.moyo@example.com", "password": "anything-at-all"}""")
                .andExpect(status().isUnauthorized());
    }

    // ---------- sessions, cookies and CSRF ----------

    @Test
    void signingInGivesANewSessionIdSoAnEarlierIdIsWorthless() throws Exception {
        browser().register("Alice Banda", "alice@example.com", PASSWORD);
        TestBrowser browser = browser().fetchCsrfToken();
        Cookie beforeSignIn = browser.sessionCookie();

        browser.postJson("/auth/login", """
                {"email": "alice@example.com", "password": "%s"}""".formatted(PASSWORD)).andExpect(status().isOk());

        assertThat(browser.sessionCookie().getValue()).isNotEqualTo(beforeSignIn.getValue());
        TestBrowser attacker = browser();
        attacker.useSessionCookie(beforeSignIn);   // session fixation: an id planted before sign-in
        attacker.perform(get("/account")).andExpect(status().isUnauthorized());
    }

    @Test
    void theSessionCookieIsHttpOnlySecureAndSameSiteStrict() throws Exception {
        // The response that creates a session sets the cookie.
        MvcResult result = mvc.perform(get("/auth/csrf")).andReturn();
        String setCookie = result.getResponse().getHeader("Set-Cookie");

        assertThat(setCookie).startsWith(TestBrowser.SESSION_COOKIE + "=")
                .contains("HttpOnly").contains("Secure").contains("SameSite=Strict");
    }

    @Test
    void stateChangingRequestsWithoutTheCsrfTokenAreRefused() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);
        alice.forgetCsrfToken();

        alice.perform(put("/account").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Mallory\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        alice.perform(get("/account")).andExpect(jsonPath("$.fullName").value("Alice Banda"));
    }

    @Test
    void accountEndpointsNeedASignedInCustomer() throws Exception {
        mvc.perform(get("/account"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Sign in to continue"));
        mvc.perform(get("/account/recipients")).andExpect(status().isUnauthorized());
        mvc.perform(get("/account/transfers")).andExpect(status().isUnauthorized());
    }

    @Test
    void signingOutEndsTheSessionOnTheServer() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);
        Cookie copiedCookie = alice.sessionCookie();

        alice.perform(post("/auth/logout")).andExpect(status().isNoContent());

        TestBrowser attacker = browser();
        attacker.useSessionCookie(copiedCookie);
        attacker.perform(get("/account")).andExpect(status().isUnauthorized());
    }

    // ---------- account details ----------

    @Test
    void accountDetailsCanBeUpdated() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);

        alice.perform(put("/account").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "  Alice M. Banda ", "phone": "+263 77 123 4567"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Alice M. Banda"))
                .andExpect(jsonPath("$.phone").value("+263771234567"));
    }

    @Test
    void changingEmailNeedsTheCurrentPasswordAndThenSigningInUsesTheNewEmail() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);

        alice.perform(put("/account/email").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email": "alice.new@example.com", "currentPassword": "not-my-password"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").value("Current password is incorrect"));

        alice.perform(put("/account/email").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email": "alice.new@example.com", "currentPassword": "%s"}""".formatted(PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice.new@example.com"));

        browser().signIn("alice.new@example.com", PASSWORD);
    }

    @Test
    void changingThePasswordEndsOtherSessionsAndKeepsThisOne() throws Exception {
        TestBrowser laptop = browser().register("Alice Banda", "alice@example.com", PASSWORD);
        TestBrowser phone = browser().signIn("alice@example.com", PASSWORD);
        Cookie laptopCookieBefore = laptop.sessionCookie();

        laptop.perform(put("/account/password").contentType(MediaType.APPLICATION_JSON).content("""
                        {"currentPassword": "%s", "newPassword": "an-even-longer-passphrase"}""".formatted(PASSWORD)))
                .andExpect(status().isNoContent());

        phone.perform(get("/account")).andExpect(status().isUnauthorized());           // other session ended
        laptop.perform(get("/account")).andExpect(status().isOk());                    // this one continues...
        assertThat(laptop.sessionCookie().getValue()).isNotEqualTo(laptopCookieBefore.getValue()); // ...with a new id

        browser().fetchCsrfToken().postJson("/auth/login", """
                {"email": "alice@example.com", "password": "%s"}""".formatted(PASSWORD))
                .andExpect(status().isUnauthorized());
        browser().signIn("alice@example.com", "an-even-longer-passphrase");
    }

    // ---------- recipients ----------

    @Test
    void recipientsCanBeAddedViewedEditedAndDeleted_andThePayoutNumberIsNeverSentBackInFull() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);

        MvcResult created = alice.perform(post("/account/recipients").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "Nyasha Moyo", "countryCode": "zw", "phone": "+263 77 400 0011"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.countryCode").value("ZW"))
                .andExpect(jsonPath("$.maskedPhone").value("•••• 0011"))
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(content().string(not(containsString("774000011"))))
                .andReturn();
        int id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        assertThat(created.getResponse().getHeader("Location")).isEqualTo("/account/recipients/" + id);

        alice.perform(get("/account/recipients")).andExpect(jsonPath("$", hasSize(1)));
        alice.perform(get("/account/recipients/" + id)).andExpect(jsonPath("$.fullName").value("Nyasha Moyo"));

        // Edit without a phone: the saved number stays.
        alice.perform(put("/account/recipients/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "Nyasha T. Moyo", "countryCode": "ZW"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Nyasha T. Moyo"))
                .andExpect(jsonPath("$.maskedPhone").value("•••• 0011"));
        // Edit with a new phone.
        alice.perform(put("/account/recipients/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "Nyasha T. Moyo", "countryCode": "ZW", "phone": "+263774009999"}"""))
                .andExpect(jsonPath("$.maskedPhone").value("•••• 9999"));

        alice.perform(delete("/account/recipients/" + id)).andExpect(status().isNoContent());
        alice.perform(get("/account/recipients/" + id)).andExpect(status().isNotFound());
        alice.perform(get("/account/recipients")).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void recipientDetailsAreValidated() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);

        alice.perform(post("/account/recipients").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "", "countryCode": "Zimbabwe", "phone": "0774000011"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").value("Enter the recipient's full name"))
                .andExpect(jsonPath("$.errors.countryCode").value("Choose a country"))
                .andExpect(jsonPath("$.errors.phone").exists());
        alice.perform(post("/account/recipients").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "Nyasha Moyo", "countryCode": "XX", "phone": "+263774000011"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.countryCode").value("Choose a country"));
    }

    @Test
    void customersCanNeverSeeOrChangeEachOthersRecipients() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);
        TestBrowser bob = browser().register("Bob Phiri", "bob@example.com", PASSWORD);
        int alicesRecipient = createRecipient(alice, "Nyasha Moyo");

        bob.perform(get("/account/recipients")).andExpect(jsonPath("$", hasSize(0)));
        bob.perform(get("/account/recipients/" + alicesRecipient)).andExpect(status().isNotFound());
        bob.perform(put("/account/recipients/" + alicesRecipient).contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "Hijacked", "countryCode": "ZW", "phone": "+263770000000"}"""))
                .andExpect(status().isNotFound());
        bob.perform(delete("/account/recipients/" + alicesRecipient)).andExpect(status().isNotFound());

        alice.perform(get("/account/recipients/" + alicesRecipient))
                .andExpect(jsonPath("$.fullName").value("Nyasha Moyo"))
                .andExpect(jsonPath("$.maskedPhone").value("•••• 0011"));
    }

    // ---------- transfers for the signed-in customer ----------

    @Test
    void signedInTransfersUseTheSessionCustomerAndStayPrivate() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);
        TestBrowser bob = browser().register("Bob Phiri", "bob@example.com", PASSWORD);
        int alicesRecipient = createRecipient(alice, "Nyasha Moyo");

        MvcResult created = alice.perform(post("/account/transfers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"recipientId": %d, "amount": 100.00}""".formatted(alicesRecipient)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fee").value(3.00))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        int transferId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        // Bob can't send to Alice's recipient, see, or cancel Alice's transfer.
        bob.perform(post("/account/transfers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"recipientId": %d, "amount": 100.00}""".formatted(alicesRecipient)))
                .andExpect(status().isBadRequest());
        bob.perform(get("/account/transfers")).andExpect(jsonPath("$", hasSize(0)));
        bob.perform(get("/account/transfers/" + transferId)).andExpect(status().isNotFound());
        bob.perform(patch("/account/transfers/" + transferId + "/cancel")).andExpect(status().isNotFound());

        alice.perform(patch("/account/transfers/" + transferId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void aDeletedRecipientKeepsItsTransferHistoryButCanReceiveNoMore() throws Exception {
        TestBrowser alice = browser().register("Alice Banda", "alice@example.com", PASSWORD);
        int recipient = createRecipient(alice, "Nyasha Moyo");
        alice.perform(post("/account/transfers").contentType(MediaType.APPLICATION_JSON).content("""
                {"recipientId": %d, "amount": 50.00}""".formatted(recipient))).andExpect(status().isCreated());

        alice.perform(delete("/account/recipients/" + recipient)).andExpect(status().isNoContent());

        alice.perform(get("/account/transfers")).andExpect(jsonPath("$", hasSize(1)));
        alice.perform(post("/account/transfers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"recipientId": %d, "amount": 50.00}""".formatted(recipient)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.recipientId").exists());
    }

    // ---------- rate limits ----------

    @Test
    void repeatedSignInAttemptsAreRateLimited() throws Exception {
        browser().register("Alice Banda", "alice@example.com", PASSWORD);
        TestBrowser guesser = browser().fetchCsrfToken();
        String attempt = "{\"email\": \"alice@example.com\", \"password\": \"guess-number-xyz\"}";

        for (int i = 0; i < 5; i++) {
            guesser.postJson("/auth/login", attempt).andExpect(status().isUnauthorized());
        }
        guesser.postJson("/auth/login", attempt)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        // Even the right password waits until the window ends.
        guesser.postJson("/auth/login", "{\"email\": \"alice@example.com\", \"password\": \"%s\"}".formatted(PASSWORD))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void registrationsFromOneAddressAreRateLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            browser().register("Customer " + i, "customer" + i + "@example.com", PASSWORD);
        }
        browser().fetchCsrfToken().postJson("/auth/register", """
                        {"fullName": "One Too Many", "email": "extra@example.com", "password": "%s"}""".formatted(PASSWORD))
                .andExpect(status().isTooManyRequests());
    }

    // ---------- helpers ----------

    private int createRecipient(TestBrowser customer, String name) throws Exception {
        MvcResult result = customer.perform(post("/account/recipients").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "%s", "countryCode": "ZW", "phone": "+263774000011"}""".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }
}

package com.wiremit.transfers;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Acts like the web UI in a browser: keeps the session cookie between requests and sends the CSRF token
 * on every request, so tests go through the real session and CSRF handling, not mocks of it.
 */
public class TestBrowser {

    public static final String SESSION_COOKIE = "WIREMIT_SESSION";

    private final MockMvc mvc;
    private Cookie session;
    private String csrfHeader;
    private String csrfToken;

    public TestBrowser(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        if (session != null) {
            request.cookie(session);
        }
        if (csrfToken != null) {
            request.header(csrfHeader, csrfToken);
        }
        return mvc.perform(request).andDo(this::rememberSessionCookie);
    }

    public ResultActions postJson(String url, String json) throws Exception {
        return perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Like the UI does on start-up, and again after signing in or out. */
    public TestBrowser fetchCsrfToken() throws Exception {
        MvcResult result = perform(get("/auth/csrf")).andExpect(status().isOk()).andReturn();
        String body = result.getResponse().getContentAsString();
        csrfHeader = JsonPath.read(body, "$.headerName");
        csrfToken = JsonPath.read(body, "$.token");
        return this;
    }

    public TestBrowser register(String fullName, String email, String password) throws Exception {
        fetchCsrfToken();
        postJson("/auth/register", """
                {"fullName": "%s", "email": "%s", "password": "%s"}""".formatted(fullName, email, password))
                .andExpect(status().isCreated());
        return fetchCsrfToken();
    }

    public TestBrowser signIn(String email, String password) throws Exception {
        fetchCsrfToken();
        postJson("/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(email, password))
                .andExpect(status().isOk());
        return fetchCsrfToken();
    }

    public Cookie sessionCookie() {
        return session;
    }

    public void forgetCsrfToken() {
        csrfToken = null;
    }

    /** Pretend to be an attacker who copied a session cookie. */
    public void useSessionCookie(Cookie cookie) {
        this.session = cookie;
    }

    private void rememberSessionCookie(MvcResult result) {
        Cookie updated = result.getResponse().getCookie(SESSION_COOKIE);
        if (updated != null) {
            session = updated.getMaxAge() == 0 ? null : updated; // max-age 0 = the server deleted it
        }
    }
}

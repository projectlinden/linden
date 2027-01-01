package io.github.projectlinden.api.post;

import io.github.projectlinden.api.security.RequestBodyLimitFilter;
import io.github.projectlinden.api.security.SecurityConfig;
import io.github.projectlinden.core.post.CreatedPost;
import io.github.projectlinden.core.post.FeedPage;
import io.github.projectlinden.core.post.Post;
import io.github.projectlinden.core.post.PostIdTakenException;
import io.github.projectlinden.core.post.PostService;
import io.github.projectlinden.core.post.PostTooLargeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PostController.class)
@Import(SecurityConfig.class)
class PostControllerTest {

    private static final UUID USER_ID = UUID.fromString("8b2d4f60-1a3c-4e5f-9b7d-2c4e6f8a0b1d");
    private static final UUID OTHER_USER_ID = UUID.fromString("d4f6a8b0-2c1e-4a3b-8d5f-7e9a1b3c5d70");
    private static final UUID CIRCLE_ID = UUID.fromString("3c1e7a52-8f4d-4b6a-9e21-5d7f0a8c4b13");
    private static final UUID POST_ID = UUID.fromString("7e3a9c51-2b4d-4f6e-8a1c-3d5e7f9b0a2c");
    private static final String POSTS_URL = "/api/v1/circles/3c1e7a52-8f4d-4b6a-9e21-5d7f0a8c4b13/posts";   // CIRCLE_ID
    private static final String ALL_POSTS_URL = "/api/v1/posts";
    private static final byte[] PAYLOAD = {0, 72, 101, 106};
    private static final String PAYLOAD_BASE64 = "AEhlag==";   // the same 4 bytes as Base64 text

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    PostService postService;

    @ParameterizedTest
    @ValueSource(strings = {
            "00000000-0000-0000-0000-000000000000",   // all zeros
            "7e3a9c51-2b4d-1f6e-8a1c-3d5e7f9b0a2c",   // version 1
            "7e3a9c51-2b4d-4f6e-7a1c-3d5e7f9b0a2c",   // wrong variant
            "7E3A9C51-2B4D-4F6E-8A1C-3D5E7F9B0A2C",   // capitals
            "7e3a9c512b4d4f6e8a1c3d5e7f9b0a2c"})      // no dashes
    @DisplayName("an id that is not a UUID version 4 in its one written form → 400 naming the field; the service is never called")
    void create_withAnIdThatIsNotUuidVersion4_returns400(String id) throws Exception {
        // when + then
        mockMvc.perform(createRequest(createJson(id, 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("id"));
        verify(postService, never()).createPost(any(), any(), any(), any(), anyInt());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 5})
    @DisplayName("fewer than 0 or more than 4 photos → 400 naming the field; the service is never called")
    void create_withMoreThan4Photos_returns400(int photoCount) throws Exception {
        // when + then
        mockMvc.perform(createRequest(createJson(POST_ID.toString(), photoCount)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("photoCount"));
        verify(postService, never()).createPost(any(), any(), any(), any(), anyInt());
    }

    // The 64 KB limit itself lives in Post (PostTest) – here only that it reaches the phone as 413
    @Test
    @DisplayName("the sealed glimt is over the limit → 413 post_too_large")
    void create_withAPayloadOver64KB_returns413() throws Exception {
        // given
        given(postService.createPost(eq(USER_ID), eq(CIRCLE_ID), eq(POST_ID), aryEq(PAYLOAD), eq(0)))
                .willThrow(new PostTooLargeException());

        // when + then
        mockMvc.perform(createRequest(createJson(POST_ID.toString(), 0)))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.code").value("post_too_large"));
    }

    // Decided 2026-12-31: a huge body is refused before Spring reads it into memory (RequestBodyLimitFilter) – this
    // checks that the filter really runs in front of the controllers; its rules are in RequestBodyLimitFilterTest
    @Test
    @DisplayName("a request body over 128 KB → 413 request_too_large; the service is never called")
    void create_withABodyOver128KB_returns413_beforeTheController() throws Exception {
        // given – a well-formed request whose payload alone is larger than the whole limit
        String json = "{\"id\": \"" + POST_ID + "\", \"payload\": \"" + "A".repeat(RequestBodyLimitFilter.MAX_BODY_BYTES)
                + "\", \"photoCount\": 0}";

        // when + then
        mockMvc.perform(createRequest(json))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.code").value("request_too_large"));
        verify(postService, never()).createPost(any(), any(), any(), any(), anyInt());
    }

    // Threat model 10: the author is always the token's sub – a field in the body can never make someone else the author
    @Test
    @DisplayName("an authorId smuggled into the body is ignored – the author comes only from the token")
    void create_authorInTheBody_isNeverUsed() throws Exception {
        // given
        given(postService.createPost(eq(USER_ID), eq(CIRCLE_ID), eq(POST_ID), aryEq(PAYLOAD), eq(0)))
                .willReturn(new CreatedPost(new Post(POST_ID, CIRCLE_ID, USER_ID, PAYLOAD, 0), true));
        String json = "{\"id\": \"" + POST_ID + "\", \"payload\": \"" + PAYLOAD_BASE64 + "\", \"photoCount\": 0, "
                + "\"authorId\": \"" + OTHER_USER_ID + "\"}";

        // when + then
        mockMvc.perform(createRequest(json))
                .andExpect(status().isCreated());
        verify(postService).createPost(eq(USER_ID), eq(CIRCLE_ID), eq(POST_ID), aryEq(PAYLOAD), eq(0));
        verify(postService, never()).createPost(eq(OTHER_USER_ID), any(), any(), any(), anyInt());
    }

    // SEC-024: a taken id is refused without confirming which id it was
    @Test
    @DisplayName("the id belongs to someone else's glimt → 409 post_id_taken, and the answer never names the id")
    void create_idTaken_returns409_withoutEchoingTheId() throws Exception {
        // given
        given(postService.createPost(eq(USER_ID), eq(CIRCLE_ID), eq(POST_ID), aryEq(PAYLOAD), eq(0)))
                .willThrow(new PostIdTakenException());

        // when + then
        mockMvc.perform(createRequest(createJson(POST_ID.toString(), 0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("post_id_taken"))
                .andExpect(content().string(not(containsString(POST_ID.toString()))));
    }

    // Threat model 7: the cursor is parsed strictly, the page size is 1 to 50 – anything else is the phone's mistake
    @ParameterizedTest
    @CsvSource(nullValues = "none", value = {
            "not-a-cursor,       20",    // not Base64 at all
            "bm90IGEgY3Vyc29y,   20",    // Base64 of "not a cursor"
            "!!!,                20",    // not even Base64 letters
            "none,               0",
            "none,               51",
            "none,               abc"})
    @DisplayName("a broken cursor, or a page size outside 1 to 50 → 400; the service is never called")
    void feed_withABrokenCursor_orALimitOutside1To50_returns400(String after, String limit) throws Exception {
        // given
        MockHttpServletRequestBuilder request = get(POSTS_URL).with(loggedIn()).param("limit", limit);
        if (after != null) {
            request.param("after", after);
        }

        // when + then
        mockMvc.perform(request)
                .andExpect(status().isBadRequest());
        verify(postService, never()).findPosts(any(), any(), any(), anyInt());
    }

    // Threat model 8: a removed member's browser or a proxy must not keep serving the feed from a cache
    @ParameterizedTest
    @ValueSource(strings = {POSTS_URL, ALL_POSTS_URL})
    @DisplayName("both feeds answer Cache-Control: private, no-store")
    void feed_isNeverCached(String url) throws Exception {
        // given
        given(postService.findPosts(eq(USER_ID), eq(CIRCLE_ID), any(), anyInt())).willReturn(new FeedPage(List.of(), null));
        given(postService.findAllPosts(eq(USER_ID), any(), anyInt())).willReturn(new FeedPage(List.of(), null));

        // when + then
        mockMvc.perform(get(url).with(loggedIn()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Cache-Control", containsString("private")));
    }

    private static RequestPostProcessor loggedIn() {
        return jwt().jwt(token -> token.subject(USER_ID.toString()));
    }

    private static String createJson(String id, int photoCount) {
        return "{\"id\": \"" + id + "\", \"payload\": \"" + PAYLOAD_BASE64 + "\", \"photoCount\": " + photoCount + "}";
    }

    private MockHttpServletRequestBuilder createRequest(String json) {
        return post(POSTS_URL)
                .with(jwt().jwt(token -> token.subject(USER_ID.toString())))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }
}

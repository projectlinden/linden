package io.github.projectlinden.api.post;

import io.github.projectlinden.api.security.SecurityConfig;
import io.github.projectlinden.core.post.PostFileService;
import io.github.projectlinden.core.post.PhotoSize;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PostFileController.class)
@Import(SecurityConfig.class)
class PostFileControllerTest {

    private static final UUID USER_ID = UUID.fromString("8b2d4f60-1a3c-4e5f-9b7d-2c4e6f8a0b1d");
    private static final UUID POST_ID = UUID.fromString("7e3a9c51-2b4d-4f6e-8a1c-3d5e7f9b0a2c");
    private static final String FILES_URL = "/api/v1/posts/7e3a9c51-2b4d-4f6e-8a1c-3d5e7f9b0a2c/files/";
    private static final byte[] SEALED_FILE = {0, 1, 2, 3};

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    PostFileService postFileService;

    @ParameterizedTest
    @ValueSource(strings = {
            "0/preview",     // positions start at 1
            "5/preview",     // at most 4 photos
            "1/thumb",       // only preview and full
            "1/PREVIEW"})    // in its one written form
    @DisplayName("a position or size outside the list → 400; the service is never called")
    void upload_withAPositionOrSizeOutsideTheList_returns400(String slot) throws Exception {
        // when + then
        mockMvc.perform(put(FILES_URL + slot)
                        .with(jwt().jwt(token -> token.subject(USER_ID.toString())))
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content(SEALED_FILE))
                .andExpect(status().isBadRequest());
        verify(postFileService, never()).uploadFile(any(), any(), anyInt(), any(), any());
    }

    // Threat model 3 and 8 – the most important rule under the fake lock: whatever was uploaded (here a web page with
    // a script), the browser gets only bytes, guesses nothing, saves instead of showing, runs nothing, keeps nothing
    @Test
    @DisplayName("a download → plain bytes, nosniff, attachment, sandbox and no-store – whatever was uploaded")
    void download_alwaysAnswersAsPlainBytes_withNosniffAttachmentSandboxAndNoStore() throws Exception {
        // given
        byte[] pageInDisguise = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        given(postFileService.readFile(eq(USER_ID), eq(POST_ID), eq(1), eq(PhotoSize.PREVIEW))).willReturn(pageInDisguise);

        // when + then
        mockMvc.perform(get(FILES_URL + "1/preview").with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", "attachment"))
                .andExpect(header().string("Content-Security-Policy", "sandbox"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Cache-Control", containsString("private")))
                .andExpect(content().bytes(pageInDisguise));
    }
}

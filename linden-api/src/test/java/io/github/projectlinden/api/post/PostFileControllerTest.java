package io.github.projectlinden.api.post;

import io.github.projectlinden.api.security.SecurityConfig;
import io.github.projectlinden.core.post.PostFileService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PostFileController.class)
@Import(SecurityConfig.class)
class PostFileControllerTest {

    private static final UUID USER_ID = UUID.fromString("8b2d4f60-1a3c-4e5f-9b7d-2c4e6f8a0b1d");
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
}

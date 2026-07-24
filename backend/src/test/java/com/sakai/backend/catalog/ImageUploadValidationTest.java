package com.sakai.backend.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 7 hardening: image upload validates by magic bytes, not the declared
 * content type. A file renamed to {@code .jpg} but carrying non-image bytes is
 * rejected with 422; a file with a real image signature is accepted.
 */
@AutoConfigureMockMvc
class ImageUploadValidationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String adminToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@sakai.dev\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private String createProduct(String token) throws Exception {
        String name = "Upload Test " + UUID.randomUUID().toString().substring(0, 8);
        MvcResult created = mockMvc.perform(post("/api/admin/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","description":"x","brand":"TestCo","status":"ACTIVE"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void nonImageBytesRenamedAsJpgAreRejectedWith422() throws Exception {
        String token = adminToken();
        String productId = createProduct(token);

        MockMultipartFile bogus = new MockMultipartFile(
                "file", "evil.jpg", MediaType.IMAGE_JPEG_VALUE, "GET / HTTP/1.1\r\nHost: evil".getBytes());

        mockMvc.perform(multipart("/api/admin/products/" + productId + "/images/upload")
                        .file(bogus)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().is(422));
    }

    @Test
    void realImageSignatureIsAcceptedAndAttached() throws Exception {
        String token = adminToken();
        String productId = createProduct(token);

        // A minimal payload whose leading bytes are the PNG signature. The service
        // validates format by magic bytes, so a valid signature is sufficient.
        byte[] pngSignature = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        MockMultipartFile png = new MockMultipartFile("file", "photo.png", MediaType.IMAGE_PNG_VALUE, pngSignature);

        MvcResult result = mockMvc.perform(multipart("/api/admin/products/" + productId + "/images/upload")
                        .file(png)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode detail = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode images = detail.get("images");
        assertThat(images).isNotNull();
        assertThat(images).hasSize(1);
        assertThat(images.get(0).get("url").asText()).endsWith(".png");
    }
}

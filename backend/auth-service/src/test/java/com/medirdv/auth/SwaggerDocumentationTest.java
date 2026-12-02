package com.medirdv.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SwaggerDocumentationTest {
    @Autowired MockMvc mvc;

    @Test void servesSwaggerUiAndTheReviewedContract() throws Exception {
        mvc.perform(get("/swagger-ui.html")).andExpect(status().isOk());
        mvc.perform(get("/auth-swagger-init.js")).andExpect(status().isOk());
        mvc.perform(get("/webjars/swagger-ui/5.20.1/swagger-ui-bundle.js")).andExpect(status().isOk());
        byte[] served = mvc.perform(get("/auth.openapi.yaml")).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(served).isEqualTo(Files.readAllBytes(Path.of("../../contracts/rest/auth.openapi.yaml")));
    }
}

package org.kstacks.devs.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "devs.security.jwt-enabled=true")
class JwtSecurityTests {
    private MockMvc mockMvc;
    @Autowired private WebApplicationContext applicationContext;
    @MockitoBean private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .apply(springSecurity())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health/liveness", "/actuator/health/readiness"})
    void permitsAnonymousToHealthProbes(String uri) throws Exception {
        assertResponseFor(status().isOk(), null, uri);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/metrics", "/actuator/info", "/actuator/health"})
    void unauthorizesAnonymousFromActuatorProbes(String uri) throws Exception {
        assertResponseFor(status().isUnauthorized(), null, uri);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/metrics", "/actuator/info", "/actuator/health"})
    void forbidsStudentFromActuatorProbes(String uri) throws Exception {
        assertResponseFor(status().isForbidden(), "STUDENT", uri);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/metrics", "/actuator/info", "/actuator/health"})
    void permitsAdminToActuatorProbes(String uri) throws Exception {
        assertResponseFor(status().isOk(), "ADMIN", uri);
        assertResponseFor(status().isOk(), "DEVS_ADMIN", uri);
    }

    private void assertResponseFor(ResultMatcher response, String role, String uri) throws Exception {
        mockMvc.perform(
                role != null
                        ? get(uri).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role)))
                        : get(uri)
        ).andExpect(response);
    }
}

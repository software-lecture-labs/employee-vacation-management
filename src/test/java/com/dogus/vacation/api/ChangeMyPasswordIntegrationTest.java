package com.dogus.vacation.api;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
import com.dogus.vacation.support.TestData;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Şifre değiştirme uçtan uca (FR-05): gerçek BCrypt, gerçek JWT ve test veritabanı.
 */
class ChangeMyPasswordIntegrationTest extends AbstractIntegrationTest {

    private static final String OLD_PASSWORD = "Sifre123!";
    private static final String NEW_PASSWORD = "YeniSifre456!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Employee ayse;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        Employee newAyse = TestData.employee(departmentRepository.save(TestData.department()));
        newAyse.setPasswordHash(passwordEncoder.encode(OLD_PASSWORD));
        ayse = employeeRepository.save(newAyse);
    }

    @Test
    void afterChangeOnlyTheNewPasswordWorks() throws Exception {
        changePassword(bearer(OLD_PASSWORD), OLD_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        login(OLD_PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void wrongCurrentPasswordIs422AndNothingChanges() throws Exception {
        changePassword(bearer(OLD_PASSWORD), "Yanlis123!", NEW_PASSWORD)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("WRONG_CURRENT_PASSWORD"));

        login(OLD_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void sameOrShortNewPasswordIs400() throws Exception {
        String token = bearer(OLD_PASSWORD);

        changePassword(token, OLD_PASSWORD, OLD_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("newPassword"));
        changePassword(token, OLD_PASSWORD, "kisa")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("newPassword"));
    }

    @Test
    void withoutTokenIs401() throws Exception {
        mockMvc.perform(put("/api/me/password").contentType(MediaType.APPLICATION_JSON)
                        .content(body(OLD_PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return mockMvc.perform(put("/api/me/password").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(body(current, next)));
    }

    private static String body(String current, String next) {
        return "{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}";
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + ayse.getEmail() + "\",\"password\":\"" + password + "\"}"));
    }

    private String bearer(String password) throws Exception {
        String json = login(password).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(json, "$.accessToken");
        return "Bearer " + token;
    }
}

package com.dogus.vacation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.application.common.auth.AccessTokenIssuer;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
import com.dogus.vacation.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Bütün endpoint'lerin rol yetkisi (FR-03, plan 7.2 "Yetki" sütunu): gerçek filtre zinciri ve
 * gerçek JWT ile, her endpoint için üç şey denetlenir:
 * <ol>
 *   <li>Token yoksa 401 {@code AUTHENTICATION_REQUIRED}.</li>
 *   <li>Rolü yetmeyen kullanıcı 403 {@code ACTION_NOT_ALLOWED} alır ve istek Handler'a ulaşmaz.</li>
 *   <li>Rolü yeten kullanıcı rol engeline takılmaz (401/403 değil; kayıt olmadığı için 404,
 *       boş gövde için 400 gibi bir cevap alır).</li>
 * </ol>
 *
 * <p>Yeni bir endpoint eklendiğinde {@link #ENDPOINTS} tablosuna bir satır eklenir. Kayıt
 * gerektiren adreslerde olmayan bir id ({@value #MISSING_ID}) kullanılır.
 */
class RoleBasedAuthorizationIntegrationTest extends AbstractIntegrationTest {

    private static final long MISSING_ID = 999_999L;
    private static final String ID = "/" + MISSING_ID;

    private static final Set<Role> EVERYONE = EnumSet.allOf(Role.class);
    private static final Set<Role> HR = EnumSet.of(Role.HR);
    private static final Set<Role> MANAGER_OR_HR = EnumSet.of(Role.MANAGER, Role.HR);

    /** Plan 7.2'deki endpoint tablosu: adres ve o adresi kullanabilen roller. */
    private static final List<Endpoint> ENDPOINTS = List.of(
            new Endpoint(HttpMethod.GET, "/api/me", EVERYONE),
            new Endpoint(HttpMethod.PUT, "/api/me/password", EVERYONE),

            new Endpoint(HttpMethod.GET, "/api/departments", EVERYONE),
            new Endpoint(HttpMethod.POST, "/api/departments", HR),
            new Endpoint(HttpMethod.PUT, "/api/departments" + ID, HR),

            new Endpoint(HttpMethod.GET, "/api/employees", HR),
            new Endpoint(HttpMethod.POST, "/api/employees", HR),
            new Endpoint(HttpMethod.GET, "/api/employees" + ID, HR),
            new Endpoint(HttpMethod.PUT, "/api/employees" + ID, HR),
            new Endpoint(HttpMethod.POST, "/api/employees" + ID + "/deactivate", HR),

            new Endpoint(HttpMethod.GET, "/api/leave-types", EVERYONE),
            new Endpoint(HttpMethod.POST, "/api/leave-types", HR),
            new Endpoint(HttpMethod.PUT, "/api/leave-types" + ID, HR),

            new Endpoint(HttpMethod.GET, "/api/leave-balances/mine", EVERYONE),
            new Endpoint(HttpMethod.GET, "/api/employees" + ID + "/leave-balances", MANAGER_OR_HR),
            new Endpoint(HttpMethod.POST, "/api/leave-balances/accruals", HR),
            new Endpoint(HttpMethod.POST, "/api/leave-balances/carry-overs", HR),

            new Endpoint(HttpMethod.POST, "/api/leave-requests", EVERYONE),
            new Endpoint(HttpMethod.GET, "/api/leave-requests/mine", EVERYONE),
            new Endpoint(HttpMethod.GET, "/api/leave-requests/pending", MANAGER_OR_HR),
            new Endpoint(HttpMethod.GET, "/api/leave-requests" + ID, EVERYONE),
            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/withdraw", EVERYONE),
            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/approve", MANAGER_OR_HR),
            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/reject", MANAGER_OR_HR),
            new Endpoint(HttpMethod.GET, "/api/leave-requests/history", HR),

            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/cancel", MANAGER_OR_HR),
            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/cancel-request", EVERYONE),
            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/cancel-request/approve", MANAGER_OR_HR),
            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/cancel-request/reject", MANAGER_OR_HR),
            new Endpoint(HttpMethod.POST, "/api/leave-requests" + ID + "/cancel-request/withdraw", EVERYONE));

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AccessTokenIssuer tokenIssuer;

    private MockMvc mockMvc;
    private final Map<Role, String> tokens = new EnumMap<>(Role.class);

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        Department department = departmentRepository.save(TestData.department());
        for (Role role : Role.values()) {
            var employee = employeeRepository.save(TestData.employee(department, role));
            tokens.put(role, "Bearer " + tokenIssuer.issue(employee).value());
        }
    }

    static Stream<Endpoint> endpoints() {
        return ENDPOINTS.stream();
    }

    static Stream<Arguments> deniedCombinations() {
        return ENDPOINTS.stream().flatMap(endpoint -> Arrays.stream(Role.values())
                .filter(role -> !endpoint.allowedRoles().contains(role))
                .map(role -> Arguments.of(endpoint, role)));
    }

    static Stream<Arguments> allowedCombinations() {
        return ENDPOINTS.stream().flatMap(endpoint -> endpoint.allowedRoles().stream()
                .map(role -> Arguments.of(endpoint, role)));
    }

    @ParameterizedTest(name = "{0} token'sız → 401")
    @MethodSource("endpoints")
    void withoutTokenIs401(Endpoint endpoint) throws Exception {
        mockMvc.perform(endpoint.request())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @ParameterizedTest(name = "{0} {1} → 403")
    @MethodSource("deniedCombinations")
    void roleWithoutPermissionIs403(Endpoint endpoint, Role role) throws Exception {
        int employeesBefore = countRows("employees");
        int departmentsBefore = countRows("departments");
        int leaveTypesBefore = countRows("leave_types");

        mockMvc.perform(endpoint.request().header(HttpHeaders.AUTHORIZATION, tokens.get(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACTION_NOT_ALLOWED"));

        assertThat(countRows("employees")).isEqualTo(employeesBefore);
        assertThat(countRows("departments")).isEqualTo(departmentsBefore);
        assertThat(countRows("leave_types")).isEqualTo(leaveTypesBefore);
        assertThat(countRows("leave_balances")).isZero();
    }

    @ParameterizedTest(name = "{0} {1} → rol engeli yok")
    @MethodSource("allowedCombinations")
    void roleWithPermissionPassesTheRoleCheck(Endpoint endpoint, Role role) throws Exception {
        int status = mockMvc.perform(endpoint.request().header(HttpHeaders.AUTHORIZATION, tokens.get(role)))
                .andReturn().getResponse().getStatus();

        assertThat(status).as("%s %s", endpoint, role).isNotIn(401, 403);
    }

    /**
     * @param method       HTTP metodu
     * @param path         adres; kayıt isteyenlerde olmayan bir id ile
     * @param allowedRoles bu adresi kullanabilen roller
     */
    record Endpoint(HttpMethod method, String path, Set<Role> allowedRoles) {

        /** Gövdeli metotlarda boş bir JSON gönderilir; doğrulama yetkiden sonra çalışır. */
        MockHttpServletRequestBuilder request() {
            MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(method, path);
            if (method == HttpMethod.POST || method == HttpMethod.PUT) {
                builder.contentType(MediaType.APPLICATION_JSON).content("{}");
            }
            return builder;
        }

        @Override
        public String toString() {
            return method.name() + " " + path;
        }
    }
}

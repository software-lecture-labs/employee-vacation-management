package com.dogus.vacation.apitest.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** Güvenlik koruyucusunun kararları; ağ kullanmaz, hiçbir istek göndermez. */
class MutationGuardTest {

    private static final Map<String, Object> NO_QUERY = Map.of();

    @Test
    void readsAndLoginAreAlwaysAllowed() {
        assertThat(MutationGuard.check("GET", "/api/employees", NO_QUERY, null, false)).isEmpty();
        assertThat(MutationGuard.check("POST", "/api/auth/login", NO_QUERY, "{}", false)).isEmpty();
    }

    @Test
    void writesToNonQaRecordsAreBlocked() {
        assertThat(MutationGuard.check("PUT", "/api/employees/5", NO_QUERY, "{}", true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/employees/5/deactivate", NO_QUERY, null, true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/leave-requests/77/approve", NO_QUERY, null, true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/leave-requests/77/reject", NO_QUERY, "{}", true)).isPresent();
        assertThat(MutationGuard.check("PUT", "/api/leave-types/1", NO_QUERY, "{}", true)).isPresent();
        assertThat(MutationGuard.check("PUT", "/api/departments/2", NO_QUERY, "{}", true)).isPresent();
    }

    @Test
    void writesToRegisteredQaRecordsAndTheMissingIdAreAllowed() {
        QaIds.employee(424_242L);
        QaIds.leave(434_343L);

        assertThat(MutationGuard.check("POST", "/api/employees/424242/deactivate", NO_QUERY, null, true)).isEmpty();
        assertThat(MutationGuard.check("POST", "/api/leave-requests/434343/cancel", NO_QUERY, "{}", true)).isEmpty();
        assertThat(MutationGuard.check("POST", "/api/leave-requests/" + QaIds.MISSING_ID + "/approve", NO_QUERY, null, false))
                .isEmpty();
    }

    @Test
    void newRecordsMustCarryTheQaMarker() {
        assertThat(MutationGuard.check("POST", "/api/employees", NO_QUERY, "{\"email\":\"ali@demo.local\"}", true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/employees", NO_QUERY, "{\"email\":\"qa.1@qa-test.local\"}", true)).isEmpty();
        assertThat(MutationGuard.check("POST", "/api/employees", NO_QUERY, "{\"email\":\"QA.1@QA-TEST.LOCAL\"}", true)).isEmpty();
        assertThat(MutationGuard.check("POST", "/api/departments", NO_QUERY, "{\"name\":\"Satış\"}", true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/departments", NO_QUERY, "{\"name\":\"QA-1 Departman\"}", true)).isEmpty();
        assertThat(MutationGuard.check("POST", "/api/leave-types", NO_QUERY, "{\"name\":\"Evlilik\"}", true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/leave-requests", NO_QUERY, "{}", false)).isPresent();
        assertThat(MutationGuard.check("PUT", "/api/me/password", NO_QUERY, "{}", false)).isPresent();
    }

    @Test
    void bulkBalanceOperationsNeedTheirApprovalGate() {
        assertThat(MutationGuard.check("POST", "/api/leave-balances/accruals", Map.of("year", 2027), null, true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/leave-balances/carry-overs", Map.of("fromYear", 2025), null, true))
                .isPresent();
        assertThat(MutationGuard.check("POST", "/api/leave-balances/accruals", Map.of("year", 1900), null, false)).isEmpty();
    }

    @Test
    void unknownWriteEndpointsAreBlocked() {
        assertThat(MutationGuard.check("DELETE", "/api/departments/2", NO_QUERY, null, true)).isPresent();
        assertThat(MutationGuard.check("POST", "/api/public-holidays", NO_QUERY, "{}", true)).isPresent();
    }
}

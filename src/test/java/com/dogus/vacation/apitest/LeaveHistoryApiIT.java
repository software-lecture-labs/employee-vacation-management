package com.dogus.vacation.apitest;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.Leaves;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.Scenario;

/**
 * Şirket izin geçmişi senaryoları ({@code API_TEST_ANALYSIS.md} §9.8). Rapora ekip arkadaşlarının kayıtları
 * düşmesin diye istekler yalnızca QA çalışanının id'siyle süzülür.
 */
class LeaveHistoryApiIT extends ApiTestBase {

    @Test
    @Scenario(id = "HIS-01", category = Category.HISTORY, rule = "FR-26",
            name = "İK şirket izin geçmişini görür (en yeni önce)",
            purpose = "FR-26: İK'nın geçmişi görebildiğini, çalışan filtresinin çalıştığını ve sıralamanın en yeni olay önce olduğunu doğrulamak.",
            preconditions = "LR şeridi çalışanının bu senaryoda açılıp geri çekilen talebi (iki geçmiş satırı: PENDING, "
                    + "WITHDRAWN); QA İK. Şeridin başka olayları da listede olabilir; kontrol bu talebin satırlarıyla yapılır.",
            endpoint = "GET /api/leave-requests/history",
            expected = "200; filtre employeeId = QA çalışanı; bu talebin iki satırı sırasıyla WITHDRAWN, PENDING; "
                    + "occurredAt azalan; bütün satırlar bu çalışanın")
    void hrSeesTheHistoryNewestFirst() {
        QaData.Lane lane = QaData.lane("LR");
        var member = lane.user();
        long id = Leaves.submit(member, "ANNUAL", lane.cursor().take(1));
        ApiRequest.post("/api/leave-requests/" + id + "/withdraw").as(member)
                .step("Hazırlık: talep geri çekilir (ikinci geçmiş satırı)").setup().expect(200).send();

        ApiResponse res = ApiRequest.get("/api/leave-requests/history").as(QaData.operator())
                .query("employeeId", member.id()).query("size", 100)
                .step("İK, QA çalışanının geçmişini ister").expect(200).send();

        List<Map<String, Object>> rows = res.json().getList("history.content");
        List<String> statuses = rows.stream()
                .filter(r -> String.valueOf(r.get("leaveRequestId")).equals(String.valueOf(id)))
                .map(r -> String.valueOf(r.get("toStatus"))).toList();
        List<OffsetDateTime> times = rows.stream().map(r -> OffsetDateTime.parse(String.valueOf(r.get("occurredAt")))).toList();
        boolean newestFirst = true;
        for (int i = 1; i < times.size(); i++) {
            newestFirst &= !times.get(i).isAfter(times.get(i - 1));
        }
        res.expectThat("Durumlar en yeni önce", List.of("WITHDRAWN", "PENDING"), statuses,
                        statuses.equals(List.of("WITHDRAWN", "PENDING")))
                .expectThat("occurredAt azalan sırada", "azalan", times, newestFirst)
                .expectThat("Bütün satırlar QA çalışanının", member.id(), rows,
                        rows.stream().allMatch(r -> String.valueOf(((Map<?, ?>) r.get("employee")).get("id"))
                                .equals(String.valueOf(member.id()))));
    }
}

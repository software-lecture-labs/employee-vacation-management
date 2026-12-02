package com.dogus.vacation.apitest;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.Scenario;

/** İzin türü senaryoları ({@code API_TEST_ANALYSIS.md} §9.4). */
class LeaveTypeApiIT extends ApiTestBase {

    @Test
    @Scenario(id = "LT-01", category = Category.LEAVE_TYPE, rule = "FR-13, BR-03, BR-04",
            name = "İzin türlerini listeleme",
            purpose = "Hazır 4 izin türünün (FR-13) doğru bakiye davranışıyla listelendiğini doğrulamak.",
            preconditions = "Yıllık QA fikstürü Çalışan A (listeleme herkese açık). Salt okunur.",
            endpoint = "GET /api/leave-types",
            expected = "200; ANNUAL ve EXCUSE deductsFromBalance=true; SICK ve UNPAID false; EXCUSE annualLimitDays=5")
    void listsTheFourBuiltInLeaveTypes() {
        ApiResponse res = ApiRequest.get("/api/leave-types").as(QaData.memberA())
                .step("İzin türleri listelenir").expect(200).send();

        List<String> codes = res.json().getList("leaveTypes.code");
        res.expectThat("Hazır 4 tür listede", "ANNUAL, EXCUSE, SICK, UNPAID", codes,
                        codes.containsAll(List.of("ANNUAL", "EXCUSE", "SICK", "UNPAID")))
                .expectField("leaveTypes.find { it.code == 'ANNUAL' }.deductsFromBalance", true)
                .expectField("leaveTypes.find { it.code == 'EXCUSE' }.deductsFromBalance", true)
                .expectField("leaveTypes.find { it.code == 'SICK' }.deductsFromBalance", false)
                .expectField("leaveTypes.find { it.code == 'UNPAID' }.deductsFromBalance", false)
                .expectNumber("leaveTypes.find { it.code == 'EXCUSE' }.annualLimitDays", 5);
    }

    @Test
    @Scenario(id = "LT-07", category = Category.LEAVE_TYPE, rule = "FR-12 (pasif türle talep: SubmitLeaveHandler)",
            name = "Pasif yapılan izin türüyle talep açılamaz",
            purpose = "İK'nın bir türü pasif yapabildiğini ve pasif türle yeni talebin 422 ile reddedildiğini doğrulamak.",
            preconditions = "Kalıcı QA izin türü " + QaData.INACTIVE_TYPE_CODE + " (bakiyeden düşmez; ilk koşuda bir kez "
                    + "oluşturulur, hazır türlere dokunulmaz). Hazırlıkta aktif yapılır. Koşunun "
                    + "LR şeridi çalışanı; talep oluşmaması beklenir.",
            endpoint = "POST /api/leave-requests",
            expected = "Tür güncelleme 200 active=false; ardından bu türle talep 422 code=LEAVE_TYPE_INACTIVE")
    void inactiveLeaveTypeCannotBeRequested() {
        QaUser hr = QaData.operator();
        long typeId = QaData.inactiveTestTypeId();
        String name = "QA Pasif Tür Testi";
        ApiRequest.put("/api/leave-types/" + typeId).as(hr)
                .json(Map.of("name", name, "active", true))
                .step("Hazırlık: QA izin türü aktif yapılır").setup().expect(200).send();

        ApiRequest.put("/api/leave-types/" + typeId).as(hr)
                .json(Map.of("name", name, "active", false))
                .step("QA izin türü pasif yapılır").expect(200).send()
                .expectField("leaveType.active", false);

        QaData.Lane lane = QaData.lane("LR");
        Dates.Range range = lane.cursor().peek(1);
        Map<String, Object> body = Map.of("leaveTypeId", typeId, "startDate", range.start().toString(),
                "endDate", range.end().toString(), "reason", QaData.prefix() + " pasif tür denemesi");
        ApiRequest.post("/api/leave-requests").as(lane.user()).json(body)
                .step("Pasif türle talep açılmaya çalışılır").expect(422).send()
                .expectErrorCode("LEAVE_TYPE_INACTIVE");
    }
}

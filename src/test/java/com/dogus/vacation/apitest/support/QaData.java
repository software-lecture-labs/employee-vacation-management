package com.dogus.vacation.apitest.support;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.opentest4j.TestAbortedException;

/**
 * Test verisi. En fazla 10 kalıcı QA hesabı kullanılır ve hepsi yeniden kullanılır:
 *
 * <ol>
 *   <li><b>QA İK hesapları:</b> operatör (ilk kez {@code QaOperatorBootstrap} ile, yoksa mevcut bir İK ile API'den)
 *       ve ikinci QA İK ({@link #secondHr()}, operatörle API'den). Kalıcı "QA Otomasyon Departmanı"na bağlıdır.</li>
 *   <li><b>Yıllık fikstürler (yılda bir kez, operatörle API'den):</b> Yönetici A/B, Çalışan A/B, Yeni Başlayan,
 *       pasif çalışan ve "Şerit LR/APR" çalışanları. E-postaları yılı içerir; bakiyeleri o yıl için açılır.
 *       Şifreleri {@code QA_OPERATOR_PASSWORD} ile aynıdır; hiçbir dosyaya yazılmaz.</li>
 *   <li><b>Koşu başı hazırlık:</b> talep açan kalıcı kullanıcılar ilk kullanımda {@link #prepared} ile hazırlanır:
 *       önceki koşulardan kalan gelecek tarihli kendi talepleri kapatılır, tarihleri ve günleri serbest kalır.
 *       Tarihler kullanıcı başına {@link Dates.Cursor} ile çakışmadan dağıtılır.</li>
 * </ol>
 *
 * Her koşuda yalnızca konusu "kayıt oluşturmak" olan senaryolar (EMP-01, EMP-07, DEP-03) yeni kayıt açar.
 */
public final class QaData {

    public static final String EMAIL_DOMAIN = "@qa-test.local";
    /** Pasif tür senaryosunun (LT-07) yeniden kullanılan, bakiyeden düşmeyen QA izin türü. */
    public static final String INACTIVE_TYPE_CODE = "QA_PASIF_TUR_TESTI";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static final Map<String, Long> LEAVE_TYPE_IDS = new HashMap<>();
    private static final Map<String, QaUser> FIXTURES = new HashMap<>();
    private static final Map<String, Lane> LANES = new HashMap<>();
    private static final Map<Long, Dates.Cursor> CURSORS = new HashMap<>();
    private static final Set<Long> PREPARED = new HashSet<>();

    private static QaUser operator;
    private static String operatorFailure;
    private static QaUser secondHr;
    private static String secondHrFailure;
    private static Long departmentId;

    private QaData() {
    }

    /** Koşu öneki: {@code QA-<koşuNo>}. */
    public static String prefix() {
        return "QA-" + ApiTestSettings.runId();
    }

    // ================================================================ kalıcı İK hesapları

    /** Kalıcı QA İK (test operatörü); ilk çağrıda bulunur ya da bir kez oluşturulur. */
    public static synchronized QaUser operator() {
        if (operatorFailure != null) {
            throw new TestAbortedException(operatorFailure);
        }
        if (operator == null) {
            try {
                operator = acquireHr("QA operatör İK", "Otomasyon Operatörü", ApiTestSettings.operatorEmail(),
                        ApiTestSettings.operatorPassword(), "QA_OPERATOR_PASSWORD", QaData::bootstrapToken);
            } catch (TestAbortedException e) {
                operatorFailure = "QA operatör hesabı hazırlanamadı: " + e.getMessage();
                throw new TestAbortedException(operatorFailure);
            }
        }
        return operator;
    }

    /** İkinci kalıcı QA İK; yalnızca {@code @RequiresSecondQaHr} senaryolarında ve onay verilince kullanılır. */
    public static synchronized QaUser secondHr() {
        if (secondHrFailure != null) {
            throw new TestAbortedException(secondHrFailure);
        }
        if (secondHr == null) {
            try {
                secondHr = acquireHr("İkinci QA İK", "İkinci İK", ApiTestSettings.secondHrEmail(),
                        ApiTestSettings.secondHrPassword(), "QA_SECOND_HR_PASSWORD", () -> operator().token());
            } catch (TestAbortedException e) {
                secondHrFailure = "İkinci QA İK hesabı hazırlanamadı: " + e.getMessage();
                throw new TestAbortedException(secondHrFailure);
            }
        }
        return secondHr;
    }

    private static QaUser acquireHr(String label, String lastName, String email, Optional<String> passwordSetting,
                                    String passwordVariable, Supplier<String> creatorToken) {
        String password = requirePassword(passwordSetting, passwordVariable);
        Optional<QaUser> existing = tryLogin(email, password, label, "HR", null);
        if (existing.isPresent()) {
            RunRegistry.addRunNote(label + " (" + email + ", #" + existing.get().id() + ") yeniden kullanıldı; "
                    + "yeni İK hesabı oluşturulmadı, aktif İK sayısı değişmedi.");
            return existing.get();
        }
        String token = creatorToken.get();
        long department = departmentId(token);
        long id = create(token, "QA", lastName, email, password, "HR", null, department,
                LocalDate.now(ApiTestSettings.ZONE).minusYears(5).withDayOfYear(15), "1990-04-12", label, passwordVariable);
        RunRegistry.recordCreated("Çalışan (HR, kalıcı)", id, "QA " + lastName + " <" + email + ">", RunRegistry.RUN_SETUP);
        RunRegistry.addRunNote(label + " (" + email + ", #" + id + ") ilk kez oluşturuldu; şirketteki aktif İK sayısı "
                + "1 arttı. Hesap sonraki koşularda yeniden kullanılacak.");
        return tryLogin(email, password, label, "HR", null).orElseThrow(() ->
                new TestAbortedException(label + " oluşturuldu ama giriş yapamadı."));
    }

    /** QA operatör henüz yokken bir kez: mevcut İK hesabıyla yalnızca giriş yapılır. */
    private static String bootstrapToken() {
        String password = ApiTestSettings.bootstrapHrPassword().orElseThrow(() -> new TestAbortedException(
                "QA operatör hesabı yok ve onu oluşturmak için DEMO_PASSWORD tanımlı değil."));
        ApiResponse res = login(ApiTestSettings.bootstrapHrEmail(), password,
                "Hazırlık: mevcut İK ile giriş (yalnızca QA operatörü oluşturmak için)");
        if (res.status() != 200) {
            throw new TestAbortedException("Mevcut İK hesabıyla giriş yapılamadı: HTTP " + res.status());
        }
        return res.json().getString("accessToken");
    }

    // ================================================================ yıllık fikstürler

    /** Yıllık fikstür yöneticisi A. İzin talebi açmaz. */
    public static QaUser managerA() {
        return fixture("mgr-a", "Fikstür Yönetici A", "MANAGER", null, threeYearsAgo());
    }

    /**
     * Yıllık fikstür çalışanı A (yöneticisi {@link #managerA()}). Okuma senaryolarında ve APR-07'de (bakiye tüketme)
     * kullanılır; APR-07 öncesinde {@link #prepared} ile önceki koşuların izinleri kapatılır.
     */
    public static QaUser memberA() {
        return fixture("emp-a", "Fikstür Çalışan A", "EMPLOYEE", managerA(), threeYearsAgo());
    }

    /** Yıllık fikstür yöneticisi B (başka ekip). */
    public static QaUser managerB() {
        return fixture("mgr-b", "Fikstür Yönetici B", "MANAGER", null, threeYearsAgo());
    }

    /** Yıllık fikstür çalışanı B (yöneticisi {@link #managerB()}; başka ekipten gözlemci). */
    public static QaUser memberB() {
        return fixture("emp-b", "Fikstür Çalışan B", "EMPLOYEE", managerB(), threeYearsAgo());
    }

    /** Bu yıl işe giren yıllık fikstür: yıllık izin bakiyesi 0 gün (talep açamaz, yalnızca 422 senaryosu). */
    public static QaUser newcomer() {
        return fixture("newcomer", "Fikstür Yeni Başlayan", "EMPLOYEE", null,
                LocalDate.of(Dates.today().getYear(), 1, 1));
    }

    private static synchronized QaUser fixture(String key, String lastName, String role, QaUser manager,
                                               LocalDate hireDate) {
        QaUser cached = FIXTURES.get(key);
        if (cached != null) {
            return cached;
        }
        operator(); // operatör hazırlanamadıysa gereksiz giriş denemesi yapmadan aynı nedenle durur
        String email = "qa.fixture." + Dates.today().getYear() + "." + key + EMAIL_DOMAIN;
        String password = requirePassword(ApiTestSettings.operatorPassword(), "QA_OPERATOR_PASSWORD");
        Long managerId = manager == null ? null : manager.id();
        String label = "QA " + lastName;
        QaUser user = tryLogin(email, password, label, role, managerId).orElseGet(() -> {
            String token = operator().token();
            long id = create(token, "QA", lastName, email, password, role, managerId, departmentId(token), hireDate,
                    "1994-06-20", label, "QA_OPERATOR_PASSWORD");
            RunRegistry.recordCreated("Çalışan (" + role + ", yıllık fikstür)", id, label + " <" + email + ">",
                    RunRegistry.RUN_SETUP);
            return tryLogin(email, password, label, role, managerId).orElseThrow(() ->
                    new TestAbortedException(label + " oluşturuldu ama giriş yapamadı."));
        });
        FIXTURES.put(key, user);
        return user;
    }

    /**
     * Pasif QA fikstürü (AUTH-04, EMP-16). İlk koşuda aktif oluşturulur ve senaryo tarafından pasife alınır;
     * sonraki koşularda pasif hâliyle yeniden kullanılır (pasife alma idempotenttir). Böylece her koşuda yeni
     * hesap açılmaz.
     */
    public static synchronized QaUser inactiveFixture() {
        QaUser cached = FIXTURES.get("inactive");
        if (cached != null) {
            return cached;
        }
        operator();
        String email = "qa.fixture." + Dates.today().getYear() + ".inactive" + EMAIL_DOMAIN;
        String password = requirePassword(ApiTestSettings.operatorPassword(), "QA_OPERATOR_PASSWORD");
        String label = "QA Fikstür Pasif Çalışan";
        QaUser user = tryLogin(email, password, label, "EMPLOYEE", null).orElseGet(() -> {
            String token = operator().token();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("firstName", "QA");
            body.put("lastName", "Fikstür Pasif Çalışan");
            body.put("email", email);
            body.put("password", password);
            body.put("hireDate", threeYearsAgo().toString());
            body.put("birthDate", "1994-06-20");
            body.put("role", "EMPLOYEE");
            body.put("departmentId", departmentId(token));
            body.put("managerId", null);
            ApiResponse created = ApiRequest.post("/api/employees").as(token).json(body)
                    .step("Hazırlık: " + label + " bir kez oluşturulur").setup().send();
            if (created.status() == 201) {
                long id = created.id("employee.id");
                QaIds.employee(id);
                RunRegistry.recordAccount("EMPLOYEE", id, label + " <" + email + ">", true);
                RunRegistry.recordCreated("Çalışan (EMPLOYEE, yıllık fikstür)", id, label + " <" + email + ">",
                        RunRegistry.RUN_SETUP);
                return new QaUser(id, email, password, "EMPLOYEE", label, null, departmentId(token));
            }
            if (created.status() != 409) {
                throw new TestAbortedException(label + " oluşturulamadı: HTTP " + created.status());
            }
            long id = findInactiveQaEmployee(token, email).orElseThrow(() -> new TestAbortedException(
                    email + " kayıtlı ama QA departmanının pasif çalışanları arasında bulunamadı."));
            QaIds.employee(id);
            RunRegistry.recordAccount("EMPLOYEE", id, label + " <" + email + "> (pasif)", false);
            return new QaUser(id, email, password, "EMPLOYEE", label, null, departmentId(token));
        });
        FIXTURES.put("inactive", user);
        return user;
    }

    private static Optional<Long> findInactiveQaEmployee(String token, String email) {
        for (int page = 0; page < 20; page++) {
            ApiResponse res = ApiRequest.get("/api/employees").as(token).query("departmentId", departmentId(token))
                    .query("active", false).query("page", page).query("size", 100)
                    .step("Hazırlık: pasif QA fikstürü aranır").setup().expect(200).send();
            List<Map<String, Object>> content = res.json().getList("employees.content");
            Optional<Long> found = content.stream()
                    .filter(e -> email.equalsIgnoreCase(String.valueOf(e.get("email"))))
                    .map(e -> ((Number) e.get("id")).longValue())
                    .findFirst();
            if (found.isPresent() || page + 1 >= res.json().getInt("employees.totalPages")) {
                return found;
            }
        }
        return Optional.empty();
    }

    // ================================================================ şeritler ve koşu başı hazırlık

    /**
     * İzin talebi açan senaryoların paylaştığı kalıcı QA çalışanı, onaylayıcısı ve tarih imleci:
     * <ul>
     *   <li>{@code LR} — "Şerit LR" (yöneticisi Yönetici A): talep açma, listeleme, detay, geri çekme</li>
     *   <li>{@code APR} — "Şerit APR" (yöneticisi Yönetici A): onay, red, mazeret sınırı</li>
     *   <li>{@code CAN} — Çalışan B (yöneticisi Yönetici B): iptal akışları</li>
     * </ul>
     * Şerit ilk kullanımda {@link #prepared} ile hazırlanır: önceki koşulardan kalan gelecekteki talepleri kapatılır.
     */
    public static synchronized Lane lane(String name) {
        Lane lane = LANES.get(name);
        if (lane == null) {
            lane = switch (name) {
                case "LR" -> new Lane(prepared(fixture("lane-lr", "Şerit LR", "EMPLOYEE", managerA(), threeYearsAgo()),
                        managerA()), managerA());
                case "APR" -> new Lane(prepared(fixture("lane-apr", "Şerit APR", "EMPLOYEE", managerA(), threeYearsAgo()),
                        managerA()), managerA());
                case "CAN" -> new Lane(prepared(memberB(), managerB()), managerB());
                default -> throw new IllegalArgumentException("Bilinmeyen şerit: " + name);
            };
            LANES.put(name, lane);
        }
        return lane;
    }

    /** @param user şeridin çalışanı  @param approver talebine karar veren  @param cursor sıradaki boş tarihleri */
    public record Lane(QaUser user, QaUser approver, Dates.Cursor cursor) {
        Lane(QaUser user, QaUser approver) {
            this(user, approver, cursorOf(user));
        }
    }

    /** Bir QA kullanıcısının koşu boyunca kullanılan tarih imleci (yarından başlar). */
    public static synchronized Dates.Cursor cursorOf(QaUser user) {
        return CURSORS.computeIfAbsent(user.id(), id -> new Dates.Cursor());
    }

    /**
     * Kalıcı bir QA kullanıcısını koşuya hazırlar (koşu başına bir kez): önceki koşulardan kalan, başlangıcı
     * bugünden sonra olan talepleri kapatılır. Bekleyenleri sahibi geri çeker; onaylı veya iptal talebindekileri
     * karar veren gerekçeyle iptal eder ve günleri iade edilir. Yalnızca bu QA kullanıcısının kendi talepleri
     * listelenir ve işlenir; başlamış veya geçmiş talepler değiştirilmez.
     *
     * @param decider kullanıcının talebine karar verebilen QA kişisi (yöneticisi ya da QA İK)
     */
    public static synchronized QaUser prepared(QaUser user, QaUser decider) {
        if (!PREPARED.add(user.id())) {
            return user;
        }
        LocalDate today = Dates.today();
        List<Map<String, Object>> open = new ArrayList<>();
        for (int page = 0; page < 20; page++) {
            ApiResponse res = ApiRequest.get("/api/leave-requests/mine").as(user).query("page", page).query("size", 100)
                    .step("Hazırlık: " + user.displayName() + " önceki taleplerini listeler").setup().expect(200).send();
            List<Map<String, Object>> content = res.json().getList("leaves.content");
            content.stream()
                    .filter(l -> LocalDate.parse(String.valueOf(l.get("startDate"))).isAfter(today))
                    .filter(l -> List.of("PENDING", "APPROVED", "CANCEL_REQUESTED").contains(String.valueOf(l.get("status"))))
                    .forEach(open::add);
            if (page + 1 >= res.json().getInt("leaves.totalPages")) {
                break;
            }
        }
        for (Map<String, Object> leave : open) {
            long id = ((Number) leave.get("id")).longValue();
            QaIds.leave(id);
            if ("PENDING".equals(leave.get("status"))) {
                ApiRequest.post("/api/leave-requests/" + id + "/withdraw").as(user)
                        .step("Hazırlık: önceki koşudan kalan bekleyen QA talebi geri çekilir").setup().expect(200).send();
            } else {
                ApiRequest.post("/api/leave-requests/" + id + "/cancel").as(decider)
                        .json(Map.of("reason", prefix() + " koşu başı hazırlık: önceki QA koşusunun izni kapatılır"))
                        .step("Hazırlık: önceki koşudan kalan onaylı QA izni iptal edilir").setup().expect(200).send();
            }
        }
        if (!open.isEmpty()) {
            RunRegistry.addRunNote(user.displayName() + ": önceki koşulardan kalan " + open.size() + " gelecek tarihli QA "
                    + "talebi kapatıldı (bekleyenler geri çekildi, onaylılar iptal edilip günleri iade edildi).");
        }
        return user;
    }

    /** Yeni çalışan için geçerli istek gövdesi (henüz gönderilmemiş); ekleme senaryoları asıl istek olarak gönderir. */
    public static Map<String, Object> employeeBody(String label, String role, QaUser manager, LocalDate hireDate) {
        int seq = SEQUENCE.incrementAndGet();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", prefix());
        body.put("lastName", label + " " + String.format("%03d", seq));
        body.put("email", "qa." + ApiTestSettings.runId() + "." + String.format("%03d", seq) + EMAIL_DOMAIN);
        body.put("password", newPassword());
        body.put("hireDate", hireDate.toString());
        body.put("birthDate", "1994-06-20");
        body.put("role", role);
        body.put("departmentId", departmentId());
        body.put("managerId", manager == null ? null : manager.id());
        return body;
    }

    /** Oluşturulan çalışanı deftere ve QA kayıtlarına yazar, kullanıcı nesnesine çevirir. */
    public static QaUser registered(long id, Map<String, Object> body, QaUser manager) {
        String displayName = body.get("firstName") + " " + body.get("lastName");
        String email = String.valueOf(body.get("email"));
        String role = String.valueOf(body.get("role"));
        QaIds.employee(id);
        RunRegistry.recordCreated("Çalışan (" + role + ")", id, displayName + " <" + email + ">");
        return new QaUser(id, email, String.valueOf(body.get("password")), role, displayName,
                manager == null ? null : manager.id(), ((Number) body.get("departmentId")).longValue());
    }

    // ================================================================ departman ve izin türleri

    /** Kalıcı QA departmanının id'si; adıyla bulunur, yoksa bir kez oluşturulur. */
    public static synchronized long departmentId() {
        return departmentId(operator().token());
    }

    private static synchronized long departmentId(String token) {
        if (departmentId != null) {
            return departmentId;
        }
        for (int page = 0; page < 50; page++) {
            ApiResponse res = ApiRequest.get("/api/departments").as(token).query("page", page).query("size", 100)
                    .step("Hazırlık: QA departmanı aranır").setup().expect(200).send();
            List<Map<String, Object>> content = res.json().getList("departments.content");
            Optional<Long> found = content.stream()
                    .filter(d -> ApiTestSettings.QA_DEPARTMENT.equals(d.get("name")))
                    .map(d -> ((Number) d.get("id")).longValue())
                    .findFirst();
            if (found.isPresent()) {
                departmentId = found.get();
                QaIds.department(departmentId);
                return departmentId;
            }
            if (page + 1 >= res.json().getInt("departments.totalPages")) {
                break;
            }
        }
        departmentId = ApiRequest.post("/api/departments").as(token)
                .json(Map.of("name", ApiTestSettings.QA_DEPARTMENT))
                .step("Hazırlık: kalıcı QA departmanı bir kez oluşturulur").setup().expect(201).send()
                .id("department.id");
        QaIds.department(departmentId);
        RunRegistry.recordCreated("Departman (kalıcı)", departmentId, ApiTestSettings.QA_DEPARTMENT, RunRegistry.RUN_SETUP);
        return departmentId;
    }

    /** İzin türü id'si koduyla bulunur; id sabit varsayılmaz. */
    public static synchronized long leaveTypeId(String code) {
        Long id = leaveTypes().get(code);
        if (id == null) {
            throw new TestAbortedException("'" + code + "' kodlu izin türü bulunamadı.");
        }
        return id;
    }

    /** LT-07'nin yeniden kullanılan, bakiyeden düşmeyen QA izin türü; yoksa bir kez oluşturulur. */
    public static synchronized long inactiveTestTypeId() {
        Long id = leaveTypes().get(INACTIVE_TYPE_CODE);
        if (id == null) {
            String name = "QA Pasif Tür Testi";
            id = ApiRequest.post("/api/leave-types").as(operator())
                    .json(Map.of("code", INACTIVE_TYPE_CODE, "name", name, "deductsFromBalance", false))
                    .step("Hazırlık: kalıcı QA izin türü bir kez oluşturulur").setup().expect(201).send()
                    .id("leaveType.id");
            LEAVE_TYPE_IDS.put(INACTIVE_TYPE_CODE, id);
            RunRegistry.recordCreated("İzin türü (kalıcı)", id, INACTIVE_TYPE_CODE + " — " + name, RunRegistry.RUN_SETUP);
        }
        QaIds.leaveType(id);
        return id;
    }

    private static Map<String, Long> leaveTypes() {
        if (LEAVE_TYPE_IDS.isEmpty()) {
            List<Map<String, Object>> types = ApiRequest.get("/api/leave-types").as(operator())
                    .step("Hazırlık: izin türleri okunur").setup().expect(200).send()
                    .json().getList("leaveTypes");
            types.forEach(t -> LEAVE_TYPE_IDS.put(String.valueOf(t.get("code")), ((Number) t.get("id")).longValue()));
        }
        return LEAVE_TYPE_IDS;
    }

    // ================================================================ ortak adımlar

    private static Optional<QaUser> tryLogin(String email, String password, String label, String role, Long managerId) {
        ApiResponse res = login(email, password, "Hazırlık: " + label + " giriş yapar");
        if (res.status() == 401) {
            return Optional.empty();
        }
        if (res.status() != 200) {
            throw new TestAbortedException(label + " girişi beklenmeyen HTTP " + res.status() + " döndü.");
        }
        String actualRole = res.json().getString("employee.role");
        Object actualManager = res.json().get("employee.manager.id");
        if (!role.equals(actualRole)
                || !String.valueOf(managerId).equals(String.valueOf(actualManager == null ? null : actualManager))) {
            throw new TestAbortedException(label + " beklenen durumda değil (rol " + actualRole + ", yönetici "
                    + actualManager + "); yeniden kullanılmadı.");
        }
        long id = res.id("employee.id");
        QaIds.employee(id);
        RunRegistry.recordAccount(role, id, label + " <" + email + ">", false);
        return Optional.of(QaUser.withToken(id, email, password, role, label, managerId,
                res.json().getLong("employee.departmentId"), res.json().getString("accessToken")));
    }

    private static long create(String token, String firstName, String lastName, String email, String password,
                               String role, Long managerId, long department, LocalDate hireDate, String birthDate,
                               String label, String passwordVariable) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", firstName);
        body.put("lastName", lastName);
        body.put("email", email);
        body.put("password", password);
        body.put("hireDate", hireDate.toString());
        body.put("birthDate", birthDate);
        body.put("role", role);
        body.put("departmentId", department);
        body.put("managerId", managerId);
        ApiResponse created = ApiRequest.post("/api/employees").as(token).json(body)
                .step("Hazırlık: " + label + " bir kez oluşturulur").setup().send();
        if (created.status() == 409) {
            throw new TestAbortedException(email + " kayıtlı ama giriş yapılamıyor: " + passwordVariable
                    + " farklı olabilir ya da hesap pasife alınmış olabilir.");
        }
        if (created.status() != 201) {
            throw new TestAbortedException(label + " oluşturulamadı: HTTP " + created.status() + created.errorSummary());
        }
        long id = created.id("employee.id");
        QaIds.employee(id);
        RunRegistry.recordAccount(role, id, label + " <" + email + ">", true);
        return id;
    }

    private static ApiResponse login(String email, String password, String step) {
        ApiResponse res = ApiRequest.post("/api/auth/login")
                .json(Map.of("email", email, "password", password))
                .step(step).setup().send();
        if (res.status() == 200) {
            Masking.registerSecret(res.json().getString("accessToken"));
        }
        return res;
    }

    private static String requirePassword(Optional<String> setting, String variable) {
        String password = setting.orElseThrow(() -> new TestAbortedException(
                variable + " tanımlı değil (ortam değişkeni veya .env)."));
        if (password.length() < 8 || password.length() > 72) {
            throw new TestAbortedException(variable + " 8–72 karakter olmalı (uygulamanın şifre kuralı).");
        }
        return password;
    }

    private static LocalDate threeYearsAgo() {
        return Dates.today().minusYears(3).withDayOfYear(15);
    }

    /** 8–72 karakter kuralına uyan, koşuya özel rastgele şifre; yalnızca bellekte tutulur. */
    public static String newPassword() {
        byte[] bytes = new byte[15];
        RANDOM.nextBytes(bytes);
        String password = "Qa!" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Masking.registerSecret(password);
        return password;
    }
}

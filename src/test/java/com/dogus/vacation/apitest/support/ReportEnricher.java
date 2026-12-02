package com.dogus.vacation.apitest.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sonuç modelini okuyucuya açıklayan alanlarla zenginleştirir. Yeni sonuç üretmez; yalnızca kaydedilmiş gerçek
 * istek/cevaplardan ve test kodundaki {@link Scenario} tanımlarından türetir:
 * <ul>
 *   <li>kategori, doğrulanan iş kuralı, test sınıfı ve metodu ({@link ScenarioCatalog})</li>
 *   <li>test adımları (gönderilen isteklerin sırası), beklenen ve gerçek HTTP kodları, hata kodları</li>
 *   <li>gerçekleşen sonucun ve test sonucunun düz Türkçe açıklaması</li>
 *   <li>kategori özeti ve terimler sözlüğü</li>
 * </ul>
 */
public final class ReportEnricher {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ReportEnricher() {
    }

    @SuppressWarnings("unchecked")
    public static void enrich(Map<String, Object> model) {
        List<Map<String, Object>> scenarios = (List<Map<String, Object>>) model.get("scenarios");
        scenarios.forEach(ReportEnricher::enrichScenario);
        model.put("categories", categories(scenarios));
        model.put("glossary", glossary());
    }

    // ---------------------------------------------------------------- senaryo

    @SuppressWarnings("unchecked")
    private static void enrichScenario(Map<String, Object> s) {
        String id = String.valueOf(s.get("id"));
        ScenarioCatalog.Entry entry = ScenarioCatalog.find(id).orElse(null);
        List<String> warnings = new ArrayList<>();
        if (entry == null) {
            s.put("category", "UNKNOWN");
            s.put("categoryLabel", "Katalogda bulunamadı");
            s.put("rule", "—");
            s.put("testClass", String.valueOf(s.get("module")) + "ApiIT");
            s.put("plannedSteps", List.of());
            warnings.add("Bu senaryo kimliği test kodunda bulunamadı.");
        } else {
            Scenario a = entry.scenario();
            s.put("category", a.category().name());
            s.put("categoryLabel", a.category().label());
            s.put("rule", a.rule());
            s.put("testClass", entry.testClass());
            s.put("plannedSteps", List.of(a.plannedSteps()));
            if (!Objects.equals(entry.testMethod(), s.get("testMethod"))) {
                warnings.add("Kayıttaki test metodu (" + s.get("testMethod") + ") koddakinden (" + entry.testMethod() + ") farklı.");
            }
            if (!Objects.equals(a.endpoint(), s.get("endpoint")) || !Objects.equals(a.name(), s.get("name"))) {
                warnings.add("Senaryo adı veya endpoint'i koşudan sonra kodda değişmiş; rapordaki metin koşu anındakidir.");
            }
        }
        s.put("catalogWarnings", warnings);

        List<Map<String, Object>> exchanges = (List<Map<String, Object>>) s.get("exchanges");
        List<Map<String, Object>> main = exchanges.stream().filter(x -> !Boolean.TRUE.equals(x.get("setup"))).toList();
        s.put("steps", steps(exchanges));
        s.put("setupCount", exchanges.size() - main.size());
        s.put("mainCount", main.size());
        s.put("httpMethod", httpMethod(s, main));
        s.put("httpExpected", statuses(main, "expectedStatus"));
        s.put("httpActual", statuses(main, "actualStatus"));
        s.put("errorCodes", main.stream().map(x -> errorCode(x.get("responseBody")))
                .filter(Objects::nonNull).distinct().toList());
        int checks = main.stream().mapToInt(x -> ((List<?>) x.get("checks")).size()).sum();
        long passedChecks = main.stream().flatMap(x -> ((List<Map<String, Object>>) x.get("checks")).stream())
                .filter(c -> Boolean.TRUE.equals(c.get("passed"))).count();
        s.put("checkCount", checks);
        s.put("passedCheckCount", passedChecks);
        s.put("actualDetail", actualDetail(s, main, checks, passedChecks));
        s.put("explanation", explanation(s, main, checks, passedChecks));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> steps(List<Map<String, Object>> exchanges) {
        List<Map<String, Object>> steps = new ArrayList<>();
        for (Map<String, Object> x : exchanges) {
            Map<String, Object> step = new LinkedHashMap<>();
            step.put("kind", Boolean.TRUE.equals(x.get("setup")) ? "Hazırlık" : "Test");
            step.put("text", x.get("step"));
            step.put("request", x.get("method") + " " + x.get("path"));
            step.put("expectedStatus", x.get("expectedStatus"));
            step.put("actualStatus", x.get("actualStatus"));
            steps.add(step);
        }
        return steps;
    }

    private static String httpMethod(Map<String, Object> s, List<Map<String, Object>> main) {
        Set<String> methods = main.stream().map(x -> String.valueOf(x.get("method")))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!methods.isEmpty()) {
            return String.join(", ", methods);
        }
        String endpoint = String.valueOf(s.get("endpoint"));
        int space = endpoint.indexOf(' ');
        return space > 0 && endpoint.substring(0, space).matches("[A-Z]+") ? endpoint.substring(0, space) : "—";
    }

    /** Ana isteklerin kodları; tekrar edenler "403 ×12" biçiminde. */
    private static String statuses(List<Map<String, Object>> main, String key) {
        if (main.isEmpty()) {
            return "—";
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        main.forEach(x -> counts.merge(x.get(key) == null ? "—" : String.valueOf(x.get(key)), 1, Integer::sum));
        return counts.entrySet().stream()
                .map(e -> e.getValue() > 1 ? e.getKey() + " ×" + e.getValue() : e.getKey())
                .collect(Collectors.joining(", "));
    }

    private static String errorCode(Object body) {
        if (body == null) {
            return null;
        }
        try {
            JsonNode node = JSON.readTree(String.valueOf(body));
            JsonNode code = node.get("code");
            return code == null || code.isNull() ? null : code.asString();
        } catch (RuntimeException notJson) {
            return null;
        }
    }

    private static String actualDetail(Map<String, Object> s, List<Map<String, Object>> main, int checks, long passed) {
        if (main.isEmpty()) {
            return "Senaryo çalıştırılmadı; API'ye bu senaryonun asıl isteği gönderilmedi.";
        }
        StringBuilder text = new StringBuilder();
        for (Map<String, Object> x : main) {
            String code = errorCode(x.get("responseBody"));
            text.append(x.get("method")).append(' ').append(x.get("path")).append(" → HTTP ").append(x.get("actualStatus"));
            if (code != null) {
                text.append(" (code=").append(code).append(')');
            }
            text.append("; ");
        }
        text.append(passed).append('/').append(checks).append(" cevap kontrolü tuttu.");
        return text.toString();
    }

    private static String explanation(Map<String, Object> s, List<Map<String, Object>> main, int checks, long passed) {
        String outcome = String.valueOf(s.get("outcome"));
        Object failure = s.get("failure");
        return switch (outcome) {
            case "PASS" -> "Gerçek HTTP isteği gönderildi ve API beklendiği gibi davrandı: " + main.size()
                    + " asıl isteğin hepsi beklenen HTTP kodunu (" + s.get("httpExpected") + ") döndürdü"
                    + (checks > 0 ? " ve cevaptaki " + checks + " kontrolün tamamı tuttu (" + checkList(main) + ")." : ".");
            case "FAIL" -> "Gerçek HTTP isteği gönderildi ancak sonuç beklenenden farklı: " + failure;
            case "BLOCKED" -> "Senaryo çalıştırılmadı ve API'ye asıl istek gönderilmedi; başarı oranına dahil edilmedi. Neden: "
                    + failure;
            case "OBSERVATION" -> "Gerçek istek gönderildi ve cevap kaydedildi; beklenen davranış iş kuralı olarak kesin "
                    + "olmadığı için PASS/FAIL verilmedi. " + s.get("observation");
            default -> String.valueOf(failure);
        };
    }

    @SuppressWarnings("unchecked")
    private static String checkList(List<Map<String, Object>> main) {
        List<String> descriptions = main.stream()
                .flatMap(x -> ((List<Map<String, Object>>) x.get("checks")).stream())
                .map(c -> String.valueOf(c.get("description")))
                .distinct().toList();
        String shown = String.join("; ", descriptions.subList(0, Math.min(6, descriptions.size())));
        return descriptions.size() > 6 ? shown + "; …" : shown;
    }

    // ---------------------------------------------------------------- kategori ve sözlük

    private static List<Map<String, Object>> categories(List<Map<String, Object>> scenarios) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Category c : Category.values()) {
            List<Map<String, Object>> list = scenarios.stream().filter(s -> c.name().equals(s.get("category"))).toList();
            if (list.isEmpty()) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("key", c.name());
            row.put("label", c.label());
            row.put("description", c.description());
            row.put("total", list.size());
            for (Outcome o : Outcome.values()) {
                row.put(o.name().toLowerCase(), list.stream().filter(s -> o.name().equals(s.get("outcome"))).count());
            }
            row.put("ids", list.stream().map(s -> String.valueOf(s.get("id"))).toList());
            rows.add(row);
        }
        return rows;
    }

    private static List<Map<String, String>> glossary() {
        String[][] terms = {
                {"API / endpoint", "Uygulamanın dışarıya açtığı adres. Örn. POST /api/auth/login giriş yapmak için kullanılan adrestir."},
                {"HTTP metodu", "İsteğin türü: GET okur, POST yeni işlem/kayıt başlatır, PUT günceller."},
                {"HTTP durum kodu", "200/201/204 başarılı; 400 istek geçersiz; 401 kimlik doğrulanmadı; 403 yetki yok; "
                        + "404 kayıt yok; 409 çakışma veya durum uygun değil; 415 içerik tipi desteklenmiyor; 422 iş kuralı izin vermiyor."},
                {"JWT / Bearer token", "Girişte verilen erişim anahtarı. Sonraki isteklerde 'Authorization: Bearer <token>' "
                        + "başlığıyla gönderilir; raporda *** ile gizlenmiştir."},
                {"Rol", "EMPLOYEE (çalışan), MANAGER (yönetici), HR (İnsan Kaynakları). Yetkiler role göre değişir."},
                {"PASS / FAIL", "Gerçek istek gönderildi; sonuç beklenenle aynı (PASS) ya da farklı (FAIL)."},
                {"BLOCKED", "Senaryo çalıştırılmadı (ör. ekip verisini etkileyeceği veya ön koşulu güvenle sağlanamadığı için). "
                        + "Başarılı ya da başarısız sayılmaz; başarı oranına girmez."},
                {"GÖZLEM / KARAR BEKLİYOR", "İstek gönderildi ama beklenen iş kuralı belirsiz olduğu için PASS/FAIL verilmedi."},
                {"Hazırlık adımı", "Senaryonun ön koşulunu kuran gerçek istek (giriş, talep açma gibi). Beklenen kod gelmezse "
                        + "senaryo FAIL değil BLOCKED olur."},
                {"QA fikstürü", "Yalnızca test için oluşturulan, @qa-test.local e-postalı ve koşular arasında yeniden kullanılan hesap."},
                {"Güvenlik koruması (MutationGuard)", "Test kodunun yalnızca QA kayıtlarına yazmasına izin veren denetim; "
                        + "ekip arkadaşlarının kayıtlarına yazma isteği gönderilmeden durdurulur."},
                {"FR / BR / NFR / T", "docs/REQUIREMENTS.md'deki fonksiyonel gereksinim, iş kuralı, kalite gereksinimi ve "
                        + "transaction (tek işlemde birlikte yapılması gereken adımlar) kodları."},
        };
        List<Map<String, String>> list = new ArrayList<>();
        for (String[] t : terms) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("term", t[0]);
            m.put("meaning", t[1]);
            list.add(m);
        }
        return list;
    }
}

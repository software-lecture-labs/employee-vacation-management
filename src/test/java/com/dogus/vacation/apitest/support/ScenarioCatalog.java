package com.dogus.vacation.apitest.support;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Projede tanımlı bütün API senaryolarının kataloğu: her {@link Scenario} annotation'ı, bulunduğu test sınıfı ve
 * metoduyla. Raporlar senaryo açıklamalarını buradan alır; böylece açıklama doğrudan test kodundan gelir.
 */
public final class ScenarioCatalog {

    /** API test sınıfları (rapordaki modül sırası). */
    static final List<String> TEST_CLASSES = List.of(
            "AuthApiIT", "RoleAuthorizationApiIT", "OrganizationApiIT", "LeaveTypeApiIT", "BalanceApiIT",
            "LeaveRequestApiIT", "ApprovalApiIT", "CancellationApiIT", "LeaveHistoryApiIT", "GeneralApiIT");

    private static final String PACKAGE = "com.dogus.vacation.apitest.";

    /**
     * @param scenario annotation
     * @param testClass test sınıfının adı
     * @param testMethod test metodunun adı
     */
    public record Entry(Scenario scenario, String testClass, String testMethod) {
    }

    private static Map<String, Entry> entries;

    private ScenarioCatalog() {
    }

    /** Senaryo kimliğine göre katalog kaydı. */
    public static synchronized Map<String, Entry> entries() {
        if (entries == null) {
            Map<String, Entry> map = new LinkedHashMap<>();
            for (String simpleName : TEST_CLASSES) {
                Class<?> type = load(PACKAGE + simpleName);
                Arrays.stream(type.getDeclaredMethods())
                        .filter(m -> m.isAnnotationPresent(Scenario.class))
                        .sorted((a, b) -> a.getAnnotation(Scenario.class).id().compareTo(b.getAnnotation(Scenario.class).id()))
                        .forEach(m -> add(map, simpleName, m));
            }
            entries = map;
        }
        return entries;
    }

    public static Optional<Entry> find(String id) {
        return Optional.ofNullable(entries().get(id));
    }

    private static void add(Map<String, Entry> map, String simpleName, Method method) {
        Scenario scenario = method.getAnnotation(Scenario.class);
        Entry previous = map.put(scenario.id(), new Entry(scenario, simpleName, method.getName()));
        if (previous != null) {
            throw new IllegalStateException("Senaryo kimliği iki kez tanımlı: " + scenario.id());
        }
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Test sınıfı bulunamadı: " + name, e);
        }
    }
}

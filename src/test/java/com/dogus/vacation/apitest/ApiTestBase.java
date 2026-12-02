package com.dogus.vacation.apitest;

import org.junit.jupiter.api.extension.ExtendWith;

import com.dogus.vacation.apitest.support.ApiScenarioExtension;

/**
 * Gerçek HTTP API testlerinin ortak tabanı. Bu paketteki sınıflar {@code *ApiIT} adıyla yazılır ve
 * yalnızca {@code api-tests} Maven profiliyle çalışır:
 *
 * <pre>
 * ./mvnw -P api-tests verify -Dapi.run=true            (istekler gönderilir)
 * ./mvnw -P api-tests verify                           (ağa çıkmadan, bütün senaryolar BLOCKED)
 * </pre>
 *
 * Testler Spring bağlamı açmaz; çalışan uygulamaya ({@code -Dapi.baseUrl}, varsayılan
 * {@code http://localhost:8080}) REST Assured ile istek gönderir. Test verisi
 * {@link com.dogus.vacation.apitest.support.QaData} ile {@code QA-<koşuNo>} önekiyle oluşturulur.
 */
@ExtendWith(ApiScenarioExtension.class)
public abstract class ApiTestBase {
}

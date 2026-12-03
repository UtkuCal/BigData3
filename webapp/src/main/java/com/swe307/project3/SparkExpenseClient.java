package com.swe307.project3;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Harcama hesaplari Spark'ta yapilir. Bu sinif sadece Spark servisine istek atip
 * hesaplanmis sonucu controller'a getirir.
 */
@Service
public class SparkExpenseClient {

    public record UserTotal(double total, long count) {}

    public record ExpenseRow(String date_time, String description, String type, int count, double payment) {}

    public record UserDetail(int user_id, double total, long count, List<ExpenseRow> recent) {}

    private final RestClient rest;

    public SparkExpenseClient(@Value("${app.spark.url}") String sparkUrl) {
        this.rest = RestClient.builder().requestFactory(timeoutFactory()).baseUrl(sparkUrl).build();
    }

    /** Tum kullanicilarin toplamlari. Spark kapaliysa bos map doner (sayfa yine acilir). */
    public Map<String, UserTotal> totals() {
        try {
            Map<String, UserTotal> m = rest.get().uri("/totals").retrieve()
                    .body(new ParameterizedTypeReference<Map<String, UserTotal>>() {});
            return m == null ? Collections.emptyMap() : m;
        } catch (RestClientException e) {
            return Collections.emptyMap();
        }
    }

    public UserDetail detail(int empno) {
        try {
            return rest.get().uri("/total/{id}", empno).retrieve().body(UserDetail.class);
        } catch (RestClientException e) {
            return null;
        }
    }

    /** Spark servisi kapali/yavassa sayfa takilmasin: baglanti 2 sn, cevap 10 sn. */
    private static org.springframework.http.client.JdkClientHttpRequestFactory timeoutFactory() {
        java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofSeconds(2)).build();
        org.springframework.http.client.JdkClientHttpRequestFactory f =
                new org.springframework.http.client.JdkClientHttpRequestFactory(http);
        f.setReadTimeout(java.time.Duration.ofSeconds(10));
        return f;
    }
}

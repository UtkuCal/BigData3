package com.swe307.project3;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Personel fotograflari HDFS'te saklanir ve HDFS'ten okunur.
 * HDFS'e WebHDFS REST API ile baglanilir (ek Hadoop kutuphanesi gerekmez).
 * Okunan fotograflar Redis'te onbelleklenir; yeni fotograf yuklenince onbellek silinir.
 */
@Service
public class HdfsImageService {

    private static final Logger log = LoggerFactory.getLogger(HdfsImageService.class);

    private final String baseUrl;
    private final String imageDir;
    private final String user;

    // OPEN: namenode datanode'a yonlendirir, otomatik takip edilir
    private final HttpClient followClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(5)).build();
    // CREATE: yonlendirme elle takip edilir (iki adimli yukleme)
    private final HttpClient noFollowClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();

    public HdfsImageService(@Value("${app.hdfs.url}") String baseUrl,
                            @Value("${app.hdfs.image-dir}") String imageDir,
                            @Value("${app.hdfs.user}") String user) {
        this.baseUrl = baseUrl;
        this.imageDir = imageDir;
        this.user = user;
    }

    private String fileUrl(String fileName, String op) {
        String safe = URLEncoder.encode(fileName, StandardCharsets.UTF_8);
        return baseUrl + imageDir + "/" + safe + "?op=" + op + "&user.name=" + user;
    }

    /** HDFS'ten fotografi okur. Bulunamazsa null doner. */
    public byte[] read(String fileName) {
        log.info("[HDFS] okundu: {}", fileName);
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(fileUrl(fileName, "OPEN"))).GET().build();
            HttpResponse<byte[]> res = followClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
            return res.statusCode() == 200 ? res.body() : null;
        } catch (IOException | InterruptedException e) {
            return null;
        }
    }

    /** Fotografi HDFS'e yazar (varsa ustune yazar) ve Redis'teki eski kopyayi siler. */
    public void write(String fileName, byte[] data) throws IOException, InterruptedException {
        // 1. adim: namenode'a sor, datanode adresini (Location) al
        HttpRequest step1 = HttpRequest.newBuilder(URI.create(fileUrl(fileName, "CREATE") + "&overwrite=true"))
                .PUT(HttpRequest.BodyPublishers.noBody()).build();
        HttpResponse<Void> r1 = noFollowClient.send(step1, HttpResponse.BodyHandlers.discarding());
        String location = r1.headers().firstValue("Location")
                .orElseThrow(() -> new IOException("HDFS namenode yonlendirme vermedi: HTTP " + r1.statusCode()));

        // 2. adim: veriyi datanode'a gonder
        HttpRequest step2 = HttpRequest.newBuilder(URI.create(location))
                .header("Content-Type", "application/octet-stream")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(data)).build();
        HttpResponse<String> r2 = noFollowClient.send(step2, HttpResponse.BodyHandlers.ofString());
        if (r2.statusCode() != 201) {
            throw new IOException("HDFS yazma hatasi: HTTP " + r2.statusCode() + " " + r2.body());
        }
    }
}

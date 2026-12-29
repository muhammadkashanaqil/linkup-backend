package com.example.linkup.util;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Talks to the Supabase Storage REST API. Keys never leave the server. */
@Service
public class StorageService {
    private final HttpClient http = HttpClient.newHttpClient();
    private final String base;
    private final String key;

    public StorageService(@Value("${app.supabase.url}") String url,
                          @Value("${app.supabase.service-key}") String key,
                          @Value("${app.supabase.bucket}") String bucket) {
        this.base = url.replaceAll("/+$", "") + "/storage/v1/object/" + bucket + "/";
        this.key = key;
    }

    private HttpRequest.Builder req(String path) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).header("apikey", key);
        // Legacy service_role keys are JWTs (eyJ...) and go in Authorization too; new sb_secret_ keys only use apikey.
        if (key.startsWith("eyJ")) b.header("Authorization", "Bearer " + key);
        return b;
    }

    public void upload(String path, byte[] data, String mime) throws IOException {
        upload(path, data, mime, false);
    }

    public void upload(String path, byte[] data, String mime, boolean upsert) throws IOException {
        HttpRequest r = req(path).header("Content-Type", mime).header("x-upsert", String.valueOf(upsert))
                .POST(HttpRequest.BodyPublishers.ofByteArray(data)).build();
        try {
            HttpResponse<String> res = http.send(r, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                throw new IOException("Storage upload failed: " + res.statusCode() + " " + res.body());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }

    public InputStream download(String path) throws IOException {
        try {
            HttpResponse<InputStream> res = http.send(req(path).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            if (res.statusCode() != 200) {
                res.body().close();
                throw new IOException("Storage download failed: " + res.statusCode());
            }
            return res.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }
}

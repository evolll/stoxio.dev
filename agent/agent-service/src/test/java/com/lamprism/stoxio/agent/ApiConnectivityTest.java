package com.lamprism.stoxio.agent;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Quick connectivity test for LLM APIs. Run with:
 *   ./gradlew :agent:agent-service:test --tests "com.lamprism.stoxio.agent.ApiConnectivityTest"
 *
 * Or directly from IDE. Set the API_KEY and BASE_URL below before running.
 *
 * @author RollW
 */
public class ApiConnectivityTest {

    // --- Configure here ---
    private static final String API_KEY = "sk-99a4db0274bc4c23a05426b36d20fe12";
    private static final String BASE_URL = "https://api.deepseek.com/v1";
    private static final String MODEL = "deepseek-v4-flash";
    // ---

    public static void main(String[] args) throws Exception {
        System.out.println("=== LLM API Connectivity Test ===");
        System.out.println("Base URL: " + BASE_URL);
        System.out.println("Model: " + MODEL);
        System.out.println();

        // 1. Test TCP connection
        System.out.print("[1] TCP connect... ");
        long start = System.currentTimeMillis();
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/models"))
                    .header("Authorization", "Bearer " + API_KEY)
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            long elapsed = System.currentTimeMillis() - start;
            System.out.println("OK (" + elapsed + "ms, status=" + response.statusCode() + ")");
        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - start;
            System.out.println("FAILED (" + elapsed + "ms)");
            System.out.println("  Error: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            if (e.getCause() != null) {
                System.out.println("  Cause: " + e.getCause().getClass().getSimpleName() + ": " + e.getCause().getMessage());
            }
            System.out.println();
            System.out.println("=== Diagnosis ===");
            diagnose(e);
            return;
        }

        // 2. Test chat completion
        System.out.print("[2] Chat completion... ");
        start = System.currentTimeMillis();
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(30))
                    .build();

            String body = """
                    {"model":"%s","messages":[{"role":"user","content":"Say hi in 3 words"}],"max_tokens":20}
                    """.formatted(MODEL);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/chat/completions"))
                    .header("Authorization", "Bearer " + API_KEY)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            long elapsed = System.currentTimeMillis() - start;
            System.out.println("OK (" + elapsed + "ms, status=" + response.statusCode() + ")");
            System.out.println("  Response: " + response.body());
        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - start;
            System.out.println("FAILED (" + elapsed + "ms)");
            System.out.println("  Error: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static void diagnose(Exception e) {
        String msg = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
        String causeMsg = e.getCause() != null && e.getCause().getMessage() != null
                ? e.getCause().getMessage().toLowerCase() : "";

        if (msg.contains("timeout") || causeMsg.contains("timeout")) {
            System.out.println("  -> TCP connection timeout. The server is unreachable from this network.");
            System.out.println("  -> Try switching to a reachable endpoint (e.g. api.deepseek.com).");
        } else if (msg.contains("connection refused") || causeMsg.contains("connection refused")) {
            System.out.println("  -> Connection refused. The server actively rejected the connection.");
        } else if (msg.contains("unknown host") || causeMsg.contains("unknown host")) {
            System.out.println("  -> DNS resolution failed. Check your network/DNS settings.");
        } else if (msg.contains("ssl") || causeMsg.contains("ssl")) {
            System.out.println("  -> SSL/TLS handshake failed. Possible certificate or proxy issue.");
        } else {
            System.out.println("  -> Unknown error. Check stack trace above.");
        }
    }
}

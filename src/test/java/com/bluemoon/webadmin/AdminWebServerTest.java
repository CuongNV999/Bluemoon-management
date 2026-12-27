package com.bluemoon.webadmin;

import com.bluemoon.WebAdminApp;
import com.bluemoon.model.module1_auth.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AdminWebServerTest {

    @AfterEach
    void tearDown() {
        AdminWebServer.getInstance().stop();
    }

    @Test
    @DisplayName("WebAdminApp: Chạy trực tiếp ở chế độ --smoke như MainApp")
    void webAdminAppSmokeLaunchWorks() {
        PrintStream orig = System.out;
        ByteArrayOutputStream capture = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(capture, true, StandardCharsets.UTF_8));
            WebAdminApp.main(new String[]{"--smoke"});
        } finally {
            System.setOut(orig);
        }
        String out = capture.toString(StandardCharsets.UTF_8);
        assertTrue(out.contains("WEBADMIN_READY"), "Expected WEBADMIN_READY in stdout: " + out);
        assertFalse(AdminWebServer.getInstance().isRunning());
    }

    @Test
    @DisplayName("AdminWebServer: Phục vụ HTML/Tailwind và xác thực SSO gọi các API nghiệp vụ")
    void servesStitchHtmlAndAuthenticatedApis() throws Exception {
        AdminWebServer server = AdminWebServer.getInstance();
        server.start(0);
        assertTrue(server.isRunning());
        String base = server.getBaseUrl();

        HttpClient client = HttpClient.newHttpClient();

        HttpResponse<String> root = client.send(
                HttpRequest.newBuilder(URI.create(base + "/")).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, root.statusCode());
        assertTrue(root.body().contains("BLUE MOON"));
        assertTrue(root.body().contains("tailwindcss"));

        HttpResponse<String> unauth = client.send(
                HttpRequest.newBuilder(URI.create(base + "/api/admin/command-center")).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(401, unauth.statusCode());

        User admin = new User(1, "admin", "hash", "Quản trị viên", User.ROLE_ADMIN, User.STATUS_ACTIVE, LocalDateTime.now());
        String sso = server.issueSsoToken(admin);
        assertNotNull(sso);

        HttpResponse<String> ssoRes = client.send(
                HttpRequest.newBuilder(URI.create(base + "/api/admin/auth/sso"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"sso\":\"" + sso + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, ssoRes.statusCode());
        String token = ssoRes.body().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
        assertFalse(token.isBlank());

        String[] endpoints = {
                "/api/admin/command-center",
                "/api/admin/bills",
                "/api/admin/statistics",
                "/api/admin/apartments",
                "/api/admin/households",
                "/api/admin/households/history?householdId=1",
                "/api/admin/residents",
                "/api/admin/users",
                "/api/admin/fee-periods",
                "/api/admin/vietqr?room=P101&amount=1500000"
        };
        for (String ep : endpoints) {
            HttpResponse<String> res = client.send(
                    HttpRequest.newBuilder(URI.create(base + ep))
                            .header("Authorization", "Bearer " + token)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, res.statusCode(), "Failed endpoint " + ep + ": " + res.body());
            if ("/api/admin/residents".equals(ep) || "/api/admin/households".equals(ep)) {
                assertTrue(res.body().contains("\"idCardUnlocked\":false"), "Expected masked CCCD by default on " + ep);
            }
            if ("/api/admin/households".equals(ep)) {
                assertTrue(res.body().contains("\"apartments\":["), "Expected apartments list on " + ep);
            }
            if ("/api/admin/users".equals(ep)) {
                assertTrue(res.body().contains("\"roleDisplay\""), "Expected roleDisplay on " + ep);
            }
        }

        HttpResponse<String> selfLock = client.send(
                HttpRequest.newBuilder(URI.create(base + "/api/admin/users"))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"action\":\"toggle-lock\",\"userId\":\"1\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(400, selfLock.statusCode());

        HttpResponse<byte[]> exportRes = client.send(
                HttpRequest.newBuilder(URI.create(base + "/api/admin/residents/export?status=" + java.net.URLEncoder.encode("Tất cả", StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, exportRes.statusCode());
        assertTrue(exportRes.headers().firstValue("Content-Type").orElse("").contains("spreadsheetml.sheet"));
        assertTrue(exportRes.body().length > 100 && exportRes.body()[0] == 'P' && exportRes.body()[1] == 'K');

        HttpResponse<String> badUnlock = client.send(
                HttpRequest.newBuilder(URI.create(base + "/api/admin/residents/idcard-visibility"))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"show\":\"true\",\"password\":\"wrong-pass-xyz\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(401, badUnlock.statusCode());
    }
}

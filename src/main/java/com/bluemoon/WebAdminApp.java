package com.bluemoon;

import com.bluemoon.portal.PortalServer;
import com.bluemoon.webadmin.AdminWebServer;

import java.awt.Desktop;
import java.io.IOException;
import java.net.BindException;
import java.net.URI;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Điểm khởi chạy trực tiếp giao diện Web Admin (HTML/Tailwind) của Blue Moon Management,
 * tương tự {@link MainApp} dành cho giao diện Desktop JavaFX.
 */
public final class WebAdminApp {

    private static final int DEFAULT_PORT = 8082;
    private static final int MAX_PORT_RETRIES = 5;

    private WebAdminApp() {
    }

    public static void main(String[] args) {
        List<String> argList = args == null ? List.of() : Arrays.asList(args);
        boolean smokeMode = argList.contains("--smoke");
        boolean noBrowser = smokeMode || argList.contains("--no-browser");

        AdminWebServer server = AdminWebServer.getInstance();
        CountDownLatch keepAlive = new CountDownLatch(1);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop();
            PortalServer.getInstance().stop();
            keepAlive.countDown();
        }, "webadmin-shutdown"));

        try {
            startWithFallback(server);
            String url = server.getBaseUrl() + "/";
            System.out.println("====================================================");
            System.out.println(" Blue Moon Web Admin (HTML/Tailwind) đã sẵn sàng!");
            System.out.println(" Truy cập màn hình Đăng nhập tại: " + url);
            System.out.println(" Nhấn Stop trong IDE hoặc Ctrl+C để dừng server.");
            System.out.println("====================================================");

            if (smokeMode) {
                System.out.println("WEBADMIN_READY");
                server.stop();
                return;
            }

            if (!noBrowser) {
                openBrowser(url);
            }
            keepAlive.await();
        } catch (BindException e) {
            System.err.println("Không tìm thấy cổng trống từ " + DEFAULT_PORT
                    + " đến " + (DEFAULT_PORT + MAX_PORT_RETRIES - 1) + ": " + e.getMessage());
            System.exit(1);
        } catch (IOException | SQLException e) {
            System.err.println("Không thể khởi chạy WebAdminApp: " + e.getMessage());
            System.exit(1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            server.stop();
        }
    }

    private static void startWithFallback(AdminWebServer server) throws IOException, SQLException {
        BindException lastError = null;
        for (int offset = 0; offset < MAX_PORT_RETRIES; offset++) {
            int candidatePort = DEFAULT_PORT + offset;
            try {
                server.start(candidatePort);
                return;
            } catch (BindException e) {
                lastError = e;
            }
        }
        throw lastError != null ? lastError : new BindException("All WebAdmin ports are busy");
    }

    private static void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (IOException ignored) {
            // Người dùng có thể mở URL in ra ở console nếu hệ thống không hỗ trợ Desktop.browse
        }
    }
}

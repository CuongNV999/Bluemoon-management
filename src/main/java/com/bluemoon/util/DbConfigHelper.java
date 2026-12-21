package com.bluemoon.util;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Tiện ích đọc {@code /db.properties} để mở kết nối JDBC độc lập cho các tác vụ nền/Web Portal
 * mà không làm thay đổi hay xung đột với Singleton {@code DatabaseConnection} của JavaFX UI.
 */
public final class DbConfigHelper {

    private static final String URL;
    private static final String USER;
    private static final String PASSWORD;

    static {
        Properties props = new Properties();
        try (InputStream in = DbConfigHelper.class.getResourceAsStream("/db.properties")) {
            if (in == null) {
                throw new IllegalStateException("Không tìm thấy /db.properties");
            }
            props.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Lỗi đọc /db.properties", e);
        }
        URL = props.getProperty("db.url");
        USER = props.getProperty("db.user");
        PASSWORD = props.getProperty("db.password");
    }

    private DbConfigHelper() {
    }

    public static Connection openConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}

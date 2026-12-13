package lt.guardrail.server;

import lt.guardrail.model.Role;
import lt.guardrail.model.Tenant;
import lt.guardrail.model.TenantSettings;
import lt.guardrail.model.User;
import lt.guardrail.repository.TenantRepository;
import lt.guardrail.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class Database {

    private final String url;

    public Database(String file) throws Exception {
        Class.forName("org.sqlite.JDBC");
        Path path = Path.of(file).toAbsolutePath();
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        url = "jdbc:sqlite:" + path;
        initialize();
    }

    private Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (var statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    private void initialize() throws SQLException {
        try (Connection connection = connect(); var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS tenants (id INTEGER PRIMARY KEY, name TEXT NOT NULL, mask_emails INTEGER NOT NULL DEFAULT 1, mask_phones INTEGER NOT NULL DEFAULT 1, mask_cards INTEGER NOT NULL DEFAULT 1, mask_personal_codes INTEGER NOT NULL DEFAULT 1, mask_api_keys INTEGER NOT NULL DEFAULT 1)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY, tenant_id INTEGER NOT NULL, username TEXT NOT NULL UNIQUE, credits INTEGER NOT NULL, role TEXT NOT NULL, FOREIGN KEY (tenant_id) REFERENCES tenants(id))");
            statement.executeUpdate("INSERT OR IGNORE INTO tenants (id, name) VALUES (1, 'Company A'), (2, 'Company B')");
            statement.executeUpdate("INSERT OR IGNORE INTO users (id, tenant_id, username, credits, role) VALUES (1, 1, 'jonas', 100, 'ADMIN'), (2, 1, 'peter', 50, 'USER'), (3, 2, 'mark', 100, 'ADMIN')");
        }
    }

    public User authenticate(String username, String password) throws SQLException {
        String environmentVariable = switch (username) {
            case "jonas" -> "JONAS_PASSWORD";
            case "peter" -> "PETER_PASSWORD";
            case "mark" -> "MARK_PASSWORD";
            default -> null;
        };
        if (environmentVariable == null) {
            return null;
        }
        String expectedPassword = System.getenv().getOrDefault(environmentVariable, "demo123");
        if (!MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8), expectedPassword.getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement(
                "SELECT id, tenant_id, username, credits, role FROM users WHERE username = ?")) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return null;
                }
                return new User(result.getInt("id"), result.getInt("tenant_id"),
                        result.getString("username"), result.getInt("credits"), Role.valueOf(result.getString("role")));
            }
        }
    }

    public UserRepository loadUsers() throws SQLException {
        UserRepository repository = new UserRepository();
        try (Connection connection = connect(); var statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT id, tenant_id, username, credits, role FROM users")) {
            while (result.next()) {
                repository.addUser(new User(result.getInt("id"), result.getInt("tenant_id"),
                        result.getString("username"), result.getInt("credits"), Role.valueOf(result.getString("role"))));
            }
        }
        return repository;
    }

    public TenantRepository loadTenants() throws SQLException {
        TenantRepository repository = new TenantRepository();
        try (Connection connection = connect(); var statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT * FROM tenants")) {
            while (result.next()) {
                Tenant tenant = new Tenant(result.getInt("id"), result.getString("name"));
                TenantSettings settings = tenant.getSettings();
                settings.setMaskEmails(result.getBoolean("mask_emails"));
                settings.setMaskPhones(result.getBoolean("mask_phones"));
                settings.setMaskCards(result.getBoolean("mask_cards"));
                settings.setMaskPersonalCodes(result.getBoolean("mask_personal_codes"));
                settings.setMaskApiKeys(result.getBoolean("mask_api_keys"));
                repository.addTenant(tenant);
            }
        }
        return repository;
    }

    public void deductCredits(int userId, int amount) throws SQLException {
        try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE users SET credits = credits - ? WHERE id = ? AND credits >= ?")) {
            statement.setInt(1, amount);
            statement.setInt(2, userId);
            statement.setInt(3, amount);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Not enough credits");
            }
        }
    }

    public void saveSettings(int tenantId, TenantSettings settings) throws SQLException {
        try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE tenants SET mask_emails = ?, mask_phones = ?, mask_cards = ?, mask_personal_codes = ?, mask_api_keys = ? WHERE id = ?")) {
            statement.setBoolean(1, settings.isMaskEmails());
            statement.setBoolean(2, settings.isMaskPhones());
            statement.setBoolean(3, settings.isMaskCards());
            statement.setBoolean(4, settings.isMaskPersonalCodes());
            statement.setBoolean(5, settings.isMaskApiKeys());
            statement.setInt(6, tenantId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("Tenant not found");
            }
        }
    }
}

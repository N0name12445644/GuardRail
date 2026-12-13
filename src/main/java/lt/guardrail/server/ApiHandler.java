package lt.guardrail.server;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lt.guardrail.llm.LlmClient;
import lt.guardrail.model.LlmModel;
import lt.guardrail.model.TenantSettings;
import lt.guardrail.model.User;
import lt.guardrail.repository.TenantRepository;
import lt.guardrail.repository.UserRepository;
import lt.guardrail.service.CreditService;
import lt.guardrail.service.GuardrailService;
import lt.guardrail.service.MaskingService;
import lt.guardrail.service.PromptInjectionFilter;
import lt.guardrail.service.TenantSettingsService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

public class ApiHandler implements HttpHandler {

    private final Database database;
    private final LlmClient llmClient;
    private final Gson gson = new Gson();
    private final LlmModel model;

    public ApiHandler(Database database, LlmClient llmClient) {
        this.database = database;
        this.llmClient = llmClient;
        String modelId = System.getenv().getOrDefault("GEMINI_MODEL", "gemini-2.5-flash");
        model = new LlmModel(modelId, 5);
    }

    @Override
    public synchronized void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/health") && exchange.getRequestMethod().equals("GET")) {
                send(exchange, 200, Map.of("status", "ok"));
                return;
            }

            User user = authenticate(exchange);
            if (user == null) {
                exchange.getResponseHeaders().set("WWW-Authenticate", "Basic realm=\"Guardrail\"");
                send(exchange, 401, Map.of("error", "Invalid or missing credentials"));
                return;
            }

            String[] segments = path.split("/");
            if (segments.length != 4 || !segments[1].equals("tenants")) {
                send(exchange, 404, Map.of("error", "Endpoint not found"));
                return;
            }

            int tenantId;
            try {
                tenantId = Integer.parseInt(segments[2]);
            } catch (NumberFormatException e) {
                send(exchange, 400, Map.of("error", "Invalid tenant ID"));
                return;
            }
            if (user.getTenantId() != tenantId) {
                send(exchange, 403, Map.of("error", "Access to another tenant denied"));
                return;
            }

            UserRepository users = database.loadUsers();
            TenantRepository tenants = database.loadTenants();
            String method = exchange.getRequestMethod();

            if (segments[3].equals("settings") && method.equals("GET")) {
                send(exchange, 200, tenants.findTenant(tenantId).getSettings());
            } else if (segments[3].equals("settings") && method.equals("PUT")) {
                JsonObject json = readJson(exchange);
                TenantSettings newSettings = parseSettings(json);
                new TenantSettingsService(users, tenants).updateSettings(tenantId, user.getId(), newSettings);
                database.saveSettings(tenantId, tenants.findTenant(tenantId).getSettings());
                send(exchange, 200, tenants.findTenant(tenantId).getSettings());
            } else if (segments[3].equals("process") && method.equals("POST")) {
                JsonObject json = readJson(exchange);
                if (!json.has("text") || !json.get("text").isJsonPrimitive() || !json.get("text").getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("Text must be a string");
                }
                String text = json.get("text").getAsString();
                if (text.isBlank() || text.length() > 10000) {
                    throw new IllegalArgumentException("Text length must be between 1 and 10000 characters");
                }
                GuardrailService service = new GuardrailService(new CreditService(users),
                        new PromptInjectionFilter(), new MaskingService(), llmClient, tenants);
                String response = service.processRequest(tenantId, user.getId(), model, text);
                database.deductCredits(user.getId(), model.getCost());
                send(exchange, 200, Map.of("response", response,
                        "credits", users.findUser(tenantId, user.getId()).getCredits()));
            } else if (segments[3].equals("me") && method.equals("GET")) {
                send(exchange, 200, Map.of("username", user.getName(), "role", user.getRole().name(),
                        "tenantId", user.getTenantId(), "credits", user.getCredits()));
            } else {
                send(exchange, 404, Map.of("error", "Endpoint not found"));
            }
        } catch (JsonParseException e) {
            send(exchange, 400, Map.of("error", "Invalid JSON"));
        } catch (IllegalArgumentException e) {
            int status = "Admin access required".equals(e.getMessage()) ? 403 : 400;
            send(exchange, status, Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            send(exchange, 409, Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.err.println("Server error: " + e.getMessage());
            send(exchange, 500, Map.of("error", "Internal server error"));
        } finally {
            exchange.close();
        }
    }

    private User authenticate(HttpExchange exchange) throws Exception {
        String[] credentials = credentials(exchange);
        return credentials == null ? null : database.authenticate(credentials[0], credentials[1]);
    }

    private String[] credentials(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Basic ")) {
            return null;
        }
        try {
            String value = new String(Base64.getDecoder().decode(header.substring(6)), StandardCharsets.UTF_8);
            int separator = value.indexOf(':');
            return separator < 0 ? null : new String[]{value.substring(0, separator), value.substring(separator + 1)};
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private JsonObject readJson(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(32769);
        if (bytes.length > 32768) {
            throw new IllegalArgumentException("Request body too large");
        }
        var element = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("JSON object required");
        }
        return element.getAsJsonObject();
    }

    private TenantSettings parseSettings(JsonObject json) {
        String[] names = {"maskEmails", "maskPhones", "maskCards", "maskPersonalCodes", "maskApiKeys"};
        for (String name : names) {
            if (!json.has(name) || !json.get(name).isJsonPrimitive() || !json.get(name).getAsJsonPrimitive().isBoolean()) {
                throw new IllegalArgumentException("Missing or invalid boolean: " + name);
            }
        }
        return gson.fromJson(json, TenantSettings.class);
    }

    private void send(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] bytes = gson.toJson(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}

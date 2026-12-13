package lt.guardrail.server;

import com.sun.net.httpserver.HttpServer;
import lt.guardrail.llm.GeminiClient;
import lt.guardrail.llm.LlmClient;
import lt.guardrail.llm.MockLlmClient;

import java.net.InetSocketAddress;

public class ServerApplication {

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        String dbFile = System.getenv().getOrDefault("DB_PATH", "data/guardrail.db");
        Database database = new Database(dbFile);

        String geminiKey = System.getenv("GEMINI_API_KEY");
        LlmClient llmClient = geminiKey == null || geminiKey.isBlank()
                ? new MockLlmClient() : new GeminiClient(geminiKey);

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new ApiHandler(database, llmClient));
        server.start();
        System.out.println("Guardrail server running at http://localhost:" + port);
        System.out.println("LLM mode: " + (llmClient instanceof MockLlmClient ? "Mock" : "Gemini"));
    }
}

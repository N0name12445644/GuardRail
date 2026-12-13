package lt.guardrail.llm;

public interface LlmClient {

    String generate(String modelId, String text);

}
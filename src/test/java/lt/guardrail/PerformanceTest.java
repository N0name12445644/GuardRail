package lt.guardrail;

import lt.guardrail.llm.MockLlmClient;
import lt.guardrail.model.LlmModel;
import lt.guardrail.model.Tenant;
import lt.guardrail.model.TenantSettings;
import lt.guardrail.model.User;
import lt.guardrail.repository.TenantRepository;
import lt.guardrail.repository.UserRepository;
import lt.guardrail.service.CreditService;
import lt.guardrail.service.GuardrailService;
import lt.guardrail.service.MaskingService;
import lt.guardrail.service.PromptInjectionFilter;
import lt.guardrail.model.Role;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PerformanceTest {

    @Test
    public void compareThreeScenarios() {

        UserRepository repository = new UserRepository();
        repository.addUser(new User(1, 1, "Jonas", 100000, Role.ADMIN));

        TenantRepository tenantRepository = new TenantRepository();
        tenantRepository.addTenant(new Tenant(1, "Company A"));

        GuardrailService service = new GuardrailService(
                new CreditService(repository),
                new PromptInjectionFilter(),
                new MaskingService(),
                new MockLlmClient(),
                tenantRepository
        );

        LlmModel model = new LlmModel("mock-model", 5);

        String repeatedText =
                "Contact jonas@gmail.com or call +37061234567. ".repeat(200);

        StringBuilder uniqueBuilder = new StringBuilder();

        for (int i = 0; i < 200; i++) {
            uniqueBuilder.append(
                    String.format(
                            Locale.ROOT,
                            "Contact u%04d@gmail.com or call +3706%07d. ",
                            i,
                            i
                    )
            );
        }

        String uniqueText = uniqueBuilder.toString();

        String phrase = "This text discusses software architecture and testing. ";
        String plainText = phrase.repeat(200)
                .substring(0, repeatedText.length());

        assertEquals(9200, repeatedText.length());
        assertEquals(9200, uniqueText.length());
        assertEquals(9200, plainText.length());

        MaskingService maskingService = new MaskingService();
        TenantSettings settings = new TenantSettings();

        assertEquals(2, maskingService.mask(repeatedText, settings).getMapping().size());
        assertEquals(400, maskingService.mask(uniqueText, settings).getMapping().size());
        assertEquals(0, maskingService.mask(plainText, settings).getMapping().size());

        measure("A - Repeated data", service, model, repeatedText);
        measure("B - Unique data", service, model, uniqueText);
        measure("C - Plain text", service, model, plainText);
    }

    private void measure(
            String scenario,
            GuardrailService service,
            LlmModel model,
            String text
    ) {

        for (int i = 0; i < 200; i++) {
            service.processRequest(1, 1, model, text);
        }

        int iterations = 1000;
        long[] times = new long[iterations];

        for (int i = 0; i < iterations; i++) {

            long start = System.nanoTime();

            service.processRequest(1, 1, model, text);

            long end = System.nanoTime();

            times[i] = end - start;
        }

        Arrays.sort(times);

        int p95Index = (int) Math.ceil(iterations * 0.95) - 1;
        double p95Ms = times[p95Index] / 1_000_000.0;

        System.out.println(scenario);
        System.out.println("Text length: " + text.length());
        System.out.println("Requests measured: " + iterations);
        System.out.println("p95: " + p95Ms + " ms");
        System.out.println();

        assertTrue(
                p95Ms <= 50.0,
                scenario + " failed: p95 = " + p95Ms + " ms"
        );
    }
}
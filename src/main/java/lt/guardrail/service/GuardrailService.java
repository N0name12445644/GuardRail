
package lt.guardrail.service;

import lt.guardrail.llm.LlmClient;
import lt.guardrail.model.LlmModel;
import lt.guardrail.model.MaskingResult;
import lt.guardrail.model.TenantSettings;
import lt.guardrail.repository.TenantRepository;

public class GuardrailService {

    private final CreditService creditService;
    private final PromptInjectionFilter filter;
    private final MaskingService maskingService;
    private final LlmClient llmClient;
    private final TenantRepository tenantRepository;

    public GuardrailService(
            CreditService creditService,
            PromptInjectionFilter filter,
            MaskingService maskingService,
            LlmClient llmClient,
            TenantRepository tenantRepository
    ) {
        this.creditService = creditService;
        this.filter = filter;
        this.maskingService = maskingService;
        this.llmClient = llmClient;
        this.tenantRepository = tenantRepository;
    }

    public String processRequest(
            int tenantId,
            int userId,
            LlmModel model,
            String text
    ) {

        creditService.checkCredits(tenantId, userId, model.getCost());

        if (filter.isBlocked(text)) {
            throw new IllegalArgumentException("Prompt injection detected");
        }

        TenantSettings settings = tenantRepository.findTenant(tenantId).getSettings();
        MaskingResult result = maskingService.mask(text, settings);

        String response = llmClient.generate(
                model.getId(),
                result.getMaskedText()
        );

        if (response == null || response.isBlank()) {
            throw new IllegalStateException("Invalid LLM response");
        }

        String restoredResponse = maskingService.unmask(
                response,
                result.getMapping()
        );
/*
        System.out.println();
        System.out.println("==================================================");
        System.out.println("                 LLM GUARDRAIL DEMO");
        System.out.println("==================================================");

        System.out.println();
        System.out.println("1. ORIGINAL USER INPUT:");
        System.out.println(text);

        System.out.println();
        System.out.println("2. TEXT SENT TO GEMINI (MASKED):");
        System.out.println(result.getMaskedText());

        System.out.println();
        System.out.println("3. GEMINI RESPONSE (BEFORE UNMASKING):");
        System.out.println(response);

        System.out.println();
        System.out.println("4. FINAL RESPONSE (RESTORED):");
        System.out.println(restoredResponse);

        System.out.println();
        System.out.println("==================================================");
        System.out.println();
*/
        creditService.deductCredits(tenantId, userId, model.getCost());

        return restoredResponse;
    }
}

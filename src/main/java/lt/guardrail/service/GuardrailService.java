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

        //System.out.println(text);
        TenantSettings settings = tenantRepository.findTenant(tenantId).getSettings();
        MaskingResult result = maskingService.mask(text, settings);
        //System.out.println("Text sent to LLM: " + result.getMaskedText());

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

        creditService.deductCredits(tenantId, userId, model.getCost());

        return restoredResponse;
    }
}
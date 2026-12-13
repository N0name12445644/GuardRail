package lt.guardrail.service;

import lt.guardrail.model.Role;
import lt.guardrail.model.TenantSettings;
import lt.guardrail.model.User;
import lt.guardrail.repository.TenantRepository;
import lt.guardrail.repository.UserRepository;

public class TenantSettingsService {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;

    public TenantSettingsService(
            UserRepository userRepository,
            TenantRepository tenantRepository
    ) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
    }

    public void updateSettings(
            int tenantId,
            int userId,
            TenantSettings newSettings
    ) {
        User user = userRepository.findUser(tenantId, userId);

        if (user.getRole() != Role.ADMIN) {
            throw new IllegalArgumentException("Admin access required");
        }

        TenantSettings settings = tenantRepository.findTenant(tenantId).getSettings();

        settings.setMaskEmails(newSettings.isMaskEmails());
        settings.setMaskPhones(newSettings.isMaskPhones());
        settings.setMaskCards(newSettings.isMaskCards());
        settings.setMaskPersonalCodes(newSettings.isMaskPersonalCodes());
        settings.setMaskApiKeys(newSettings.isMaskApiKeys());
    }
}
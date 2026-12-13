package lt.guardrail;

import lt.guardrail.model.Role;
import lt.guardrail.model.Tenant;
import lt.guardrail.model.TenantSettings;
import lt.guardrail.model.User;
import lt.guardrail.repository.TenantRepository;
import lt.guardrail.repository.UserRepository;
import lt.guardrail.service.TenantSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TenantSettingsServiceTest {

    private TenantRepository tenantRepository;
    private TenantSettingsService service;

    @BeforeEach
    public void setUp() {
        UserRepository userRepository = new UserRepository();

        userRepository.addUser(new User(1, 1, "Jonas", 100, Role.ADMIN));
        userRepository.addUser(new User(2, 1, "Peter", 50, Role.USER));
        userRepository.addUser(new User(3, 2, "Mark", 100, Role.ADMIN));

        tenantRepository = new TenantRepository();
        tenantRepository.addTenant(new Tenant(1, "Company A"));
        tenantRepository.addTenant(new Tenant(2, "Company B"));

        service = new TenantSettingsService(userRepository, tenantRepository);
    }

    @Test
    public void adminCanChangeSettings() {
        TenantSettings newSettings = new TenantSettings();
        newSettings.setMaskEmails(false);

        service.updateSettings(1, 1, newSettings);

        assertFalse(tenantRepository.findTenant(1).getSettings().isMaskEmails());
        assertTrue(tenantRepository.findTenant(2).getSettings().isMaskEmails());
    }

    @Test
    public void userCannotChangeSettings() {
        TenantSettings newSettings = new TenantSettings();
        newSettings.setMaskEmails(false);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.updateSettings(1, 2, newSettings)
        );

        assertEquals("Admin access required", exception.getMessage());
        assertTrue(tenantRepository.findTenant(1).getSettings().isMaskEmails());
    }

    @Test
    public void adminCannotChangeOtherTenantSettings() {
        TenantSettings newSettings = new TenantSettings();
        newSettings.setMaskEmails(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.updateSettings(1, 3, newSettings)
        );

        assertTrue(tenantRepository.findTenant(1).getSettings().isMaskEmails());
        assertTrue(tenantRepository.findTenant(2).getSettings().isMaskEmails());
    }
}
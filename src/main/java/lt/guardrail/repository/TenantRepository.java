package lt.guardrail.repository;

import lt.guardrail.model.Tenant;

import java.util.HashMap;
import java.util.Map;

public class TenantRepository {

    private final Map<Integer, Tenant> tenants = new HashMap<>();

    public void addTenant(Tenant tenant) {
        tenants.put(tenant.getId(), tenant);
    }

    public Tenant findTenant(int tenantId) {
        Tenant tenant = tenants.get(tenantId);

        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found");
        }

        return tenant;
    }
}
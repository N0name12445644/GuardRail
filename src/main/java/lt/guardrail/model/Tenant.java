package lt.guardrail.model;

public class Tenant {

    private final int id;
    private final String name;
    private final TenantSettings settings = new TenantSettings();

    public Tenant(int id, String name) {
        this.id = id;
        this.name = name;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public TenantSettings getSettings() {
        return settings;
    }
}
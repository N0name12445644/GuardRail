package lt.guardrail.model;

public class TenantSettings {

    private boolean maskEmails = true;
    private boolean maskPhones = true;
    private boolean maskCards = true;
    private boolean maskPersonalCodes = true;
    private boolean maskApiKeys = true;

    public boolean isMaskEmails() {
        return maskEmails;
    }

    public void setMaskEmails(boolean maskEmails) {
        this.maskEmails = maskEmails;
    }

    public boolean isMaskPhones() {
        return maskPhones;
    }

    public void setMaskPhones(boolean maskPhones) {
        this.maskPhones = maskPhones;
    }

    public boolean isMaskCards() {
        return maskCards;
    }

    public void setMaskCards(boolean maskCards) {
        this.maskCards = maskCards;
    }

    public boolean isMaskPersonalCodes() {
        return maskPersonalCodes;
    }

    public void setMaskPersonalCodes(boolean maskPersonalCodes) {
        this.maskPersonalCodes = maskPersonalCodes;
    }

    public boolean isMaskApiKeys() {
        return maskApiKeys;
    }

    public void setMaskApiKeys(boolean maskApiKeys) {
        this.maskApiKeys = maskApiKeys;
    }
}
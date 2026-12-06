package com.quizverse.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "credit_package")
public class CreditPackage {

    @Id
    private String id;
    private String name;
    private int credits;
    @Column(name = "bonus_credits")
    private int bonusCredits;
    @Column(name = "price_cents")
    private int priceCents;
    private String currency = "TRY";
    private boolean active = true;
    @Column(name = "sort_order")
    private int sortOrder;

    public CreditPackage() {
    }

    public int totalCredits() {
        return credits + bonusCredits;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getCredits() { return credits; }
    public void setCredits(int credits) { this.credits = credits; }
    public int getBonusCredits() { return bonusCredits; }
    public void setBonusCredits(int bonusCredits) { this.bonusCredits = bonusCredits; }
    public int getPriceCents() { return priceCents; }
    public void setPriceCents(int priceCents) { this.priceCents = priceCents; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}

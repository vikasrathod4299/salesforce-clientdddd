package com.powertakeoff.salesforce.client.testmodel;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;

/** A mutable POJO DTO: populated through setters where present, through fields otherwise. */
@SObject("Opportunity")
public class TestOpportunity {

    @SField("Id")
    private String id;

    @SField("Name")
    private String name;

    @SField("Amount")
    private BigDecimal amount;

    @SField("CloseDate")
    private LocalDate closeDate;

    /** No setter: populated through the field. */
    @SField("StageName")
    private String stageName;

    /** No setter: populated through the field. */
    @SParent("Account")
    private TestAccount account;

    /** Unannotated: never mapped. */
    private String displayName;

    private int setterCalls;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
        setterCalls++;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
        setterCalls++;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
        setterCalls++;
    }

    public LocalDate getCloseDate() {
        return closeDate;
    }

    public void setCloseDate(LocalDate closeDate) {
        this.closeDate = closeDate;
        setterCalls++;
    }

    public String getStageName() {
        return stageName;
    }

    public TestAccount getAccount() {
        return account;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    /** Number of annotated-property setter invocations (proves setters are used). */
    public int setterCalls() {
        return setterCalls;
    }
}

package com.powertakeoff.salesforce.soql;

import com.powertakeoff.salesforce.soql.meta.Condition;
import com.powertakeoff.salesforce.soql.meta.DateLiteral;
import com.powertakeoff.salesforce.soql.meta.Path;
import com.powertakeoff.salesforce.soql.testmodel.Industry;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount_;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity_;
import com.powertakeoff.salesforce.soql.testmodel.TestUser_;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class SoqlQueryTest {

    private static final TestAccount_<TestAccount> a = TestAccount_.testAccount;
    private static final TestOpportunity_<TestOpportunity> o = TestOpportunity_.testOpportunity;

    @Test
    void minimalQuery() {
        assertThat(Soql.from(a).select(a.id, a.name).toSoql()).isEqualTo("SELECT Id, Name FROM Account");
    }

    @Test
    void planExampleQuery() {
        String soql = Soql.from(a)
                .select(a.id, a.name, a.owner().name)
                .where(a.owner().name.eq("Enterprise").and(a.lastModifiedDate.eq(DateLiteral.lastNDays(7))))
                .orderBy(a.name.asc())
                .limit(200)
                .toSoql();
        assertThat(soql).isEqualTo("SELECT Id, Name, Owner.Name FROM Account"
                + " WHERE Owner.Name = 'Enterprise' AND LastModifiedDate = LAST_N_DAYS:7"
                + " ORDER BY Name ASC LIMIT 200");
    }

    @Test
    void everyClauseInOrder() {
        String soql = Soql.from(a)
                .select(a.id, a.opportunities().select(o.id).limit(3))
                .where(a.industry.eq(Industry.TECHNOLOGY))
                .withSecurityEnforced()
                .orderBy(a.name.desc().nullsFirst(), a.id.asc())
                .limit(10)
                .offset(20)
                .toSoql();
        assertThat(soql).isEqualTo("SELECT Id, (SELECT Id FROM Opportunities LIMIT 3) FROM Account"
                + " WHERE Industry = 'Technology' WITH SECURITY_ENFORCED"
                + " ORDER BY Name DESC NULLS FIRST, Id ASC LIMIT 10 OFFSET 20");
    }

    @Test
    void withClauseComesAfterWhereAndLastCallWins() {
        SoqlQuery<TestAccount> q = Soql.from(a).select(a.id).where(a.active.isTrue());
        assertThat(q.withUserMode().toSoql()).isEqualTo("SELECT Id FROM Account WHERE Active__c = true WITH USER_MODE");
        assertThat(q.withUserMode().withSecurityEnforced().toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE Active__c = true WITH SECURITY_ENFORCED");
        assertThat(q.withSecurityEnforced().withUserMode().toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE Active__c = true WITH USER_MODE");
        assertThat(Soql.from(a).select(a.id).withUserMode().orderBy(a.id.asc()).toSoql())
                .isEqualTo("SELECT Id FROM Account WITH USER_MODE ORDER BY Id ASC");
    }

    @Test
    void parentPathsUpToFiveLevels() {
        assertThat(Soql.from(a).select(a.owner().manager().manager().email).toSoql())
                .isEqualTo("SELECT Owner.Manager.Manager.Email FROM Account");
        TestAccount_<TestAccount> depth5 = a.parent().parent().parent().parent().parent();
        assertThat(Soql.from(a).select(depth5.name).toSoql())
                .isEqualTo("SELECT Parent.Parent.Parent.Parent.Parent.Name FROM Account");
        assertThat(Soql.from(o).select(o.account().owner().name).toSoql())
                .isEqualTo("SELECT Account.Owner.Name FROM Opportunity");
    }

    @Test
    void depthSixFailsAtRenderTime() {
        TestUser_<TestAccount> depth6 = a.parent().parent().parent().parent().parent().owner();
        assertThat(depth6.path().depth()).isEqualTo(6);
        SoqlQuery<TestAccount> select = Soql.from(a).select(a.id, depth6.name);
        assertThatIllegalStateException().isThrownBy(select::toSoql)
                .withMessageContaining("at most 5").withMessageContaining("Parent.Parent.Parent.Parent.Parent.Owner.Name");
        SoqlQuery<TestAccount> where = Soql.from(a).select(a.id).where(depth6.name.eq("x"));
        assertThatIllegalStateException().isThrownBy(where::toSoql);
        assertThatIllegalStateException().isThrownBy(where::toCountSoql);
        SoqlQuery<TestAccount> order = Soql.from(a).select(a.id).orderBy(depth6.name.asc());
        assertThatIllegalStateException().isThrownBy(order::toSoql);
    }

    @Test
    void selectAllExcludesRelationships() {
        assertThat(Soql.from(a).selectAll().toSoql()).isEqualTo("SELECT Id, Name, AnnualRevenue, NumberOfEmployees,"
                + " Active__c, Industry, Regions__c, SLAExpirationDate__c, LastModifiedDate FROM Account");
    }

    @Test
    void selectAllCombinesWithExplicitRelationshipsAndDedups() {
        assertThat(Soql.from(a).select(a.name).selectAll().select(a.owner().name, a.id).toSoql())
                .isEqualTo("SELECT Name, Id, AnnualRevenue, NumberOfEmployees, Active__c, Industry, Regions__c,"
                        + " SLAExpirationDate__c, LastModifiedDate, Owner.Name FROM Account");
    }

    @Test
    void duplicateSelectsAreRemovedPreservingOrder() {
        assertThat(Soql.from(a).select(a.name, a.id, a.name).select(a.id, a.owner().name, a.owner().name).toSoql())
                .isEqualTo("SELECT Name, Id, Owner.Name FROM Account");
        assertThat(Soql.from(a)
                .select(a.opportunities().select(o.id), a.opportunities().select(o.id))
                .toSoql()).isEqualTo("SELECT (SELECT Id FROM Opportunities) FROM Account");
    }

    @Test
    void whereReplacesAndAndCombines() {
        SoqlQuery<TestAccount> q = Soql.from(a).select(a.id);
        assertThat(q.and(a.name.eq("x")).toSoql()).isEqualTo("SELECT Id FROM Account WHERE Name = 'x'");
        assertThat(q.where(a.name.eq("x")).where(a.name.eq("y")).toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE Name = 'y'");
        assertThat(q.where(a.name.eq("x").or(a.name.eq("y"))).and(a.active.isTrue()).toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE (Name = 'x' OR Name = 'y') AND Active__c = true");
        assertThat(q.where(Condition.not(a.name.like("A%"))).toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE NOT (Name LIKE 'A%')");
    }

    @Test
    void orderByAppends() {
        assertThat(Soql.from(a).select(a.id).orderBy(a.name.asc()).orderBy(a.id.desc().nullsLast()).toSoql())
                .isEqualTo("SELECT Id FROM Account ORDER BY Name ASC, Id DESC NULLS LAST");
    }

    @Test
    void limitAndOffsetValidation() {
        SoqlQuery<TestAccount> q = Soql.from(a).select(a.id);
        assertThat(q.limit(0).toSoql()).isEqualTo("SELECT Id FROM Account LIMIT 0");
        assertThat(q.offset(0).toSoql()).isEqualTo("SELECT Id FROM Account OFFSET 0");
        assertThat(q.offset(2000).limit(5).toSoql()).isEqualTo("SELECT Id FROM Account LIMIT 5 OFFSET 2000");
        assertThat(q.limit(1).limit(2).toSoql()).isEqualTo("SELECT Id FROM Account LIMIT 2");
        assertThatIllegalArgumentException().isThrownBy(() -> q.limit(-1)).withMessageContaining("limit");
        assertThatIllegalArgumentException().isThrownBy(() -> q.offset(-1)).withMessageContaining("offset");
        assertThatIllegalArgumentException().isThrownBy(() -> q.offset(2001)).withMessageContaining("2000");
    }

    @Test
    void countQueryIgnoresSelectOrderLimitOffset() {
        SoqlQuery<TestAccount> q = Soql.from(a).select(a.id, a.name)
                .where(a.annualRevenue.ge(new BigDecimal("1E+3")))
                .withUserMode()
                .orderBy(a.name.asc())
                .limit(10)
                .offset(5);
        assertThat(q.toCountSoql())
                .isEqualTo("SELECT COUNT() FROM Account WHERE AnnualRevenue >= 1000 WITH USER_MODE");
        assertThat(Soql.from(a).toCountSoql()).isEqualTo("SELECT COUNT() FROM Account");
    }

    @Test
    void nothingSelectedFails() {
        assertThatIllegalStateException().isThrownBy(() -> Soql.from(a).where(a.name.eq("x")).toSoql())
                .withMessageContaining("no fields selected");
    }

    @Test
    void queriesAreImmutableAndReusable() {
        SoqlQuery<TestAccount> base = Soql.from(a).select(a.id);
        SoqlQuery<TestAccount> filtered = base.where(a.name.eq("x"));
        SoqlQuery<TestAccount> wider = base.select(a.name);
        base.orderBy(a.name.asc());
        base.limit(5);
        base.offset(5);
        base.withSecurityEnforced();
        base.selectAll();
        base.and(a.active.isTrue());
        assertThat(base.toSoql()).isEqualTo("SELECT Id FROM Account");
        assertThat(filtered.toSoql()).isEqualTo("SELECT Id FROM Account WHERE Name = 'x'");
        assertThat(wider.toSoql()).isEqualTo("SELECT Id, Name FROM Account");
        assertThat(filtered.and(a.active.isTrue()).toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE Name = 'x' AND Active__c = true");
        assertThat(filtered.toSoql()).isEqualTo("SELECT Id FROM Account WHERE Name = 'x'");
    }

    @Test
    void sharedConstantQueryIsThreadSafe() throws Exception {
        SoqlQuery<TestAccount> shared = Soql.from(a).select(a.id).where(a.active.isTrue());
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 64; i++) {
                int n = i;
                results.add(pool.submit(() -> shared.and(a.numberOfEmployees.gt(n)).limit(n).toSoql()));
            }
            for (int i = 0; i < results.size(); i++) {
                assertThat(results.get(i).get()).isEqualTo("SELECT Id FROM Account WHERE Active__c = true"
                        + " AND NumberOfEmployees > " + i + " LIMIT " + i);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(shared.toSoql()).isEqualTo("SELECT Id FROM Account WHERE Active__c = true");
    }

    @Test
    void literalInjectionIsNeutralised() {
        assertThat(Soql.from(a).select(a.id).where(a.name.eq("x' OR Name != '")).toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE Name = 'x\\' OR Name != \\''");
        assertThat(Soql.from(a).select(a.id).where(a.name.contains("%' OR Id != '")).toSoql())
                .isEqualTo("SELECT Id FROM Account WHERE Name LIKE '%\\%\\' OR Id != \\'%'");
    }

    @Test
    void metadata() {
        SoqlQuery<TestAccount> q = Soql.from(a);
        assertThat(q.resultType()).isEqualTo(TestAccount.class);
        assertThat(q.sobjectName()).isEqualTo("Account");
        assertThat(q.toString()).contains("Account");
    }

    @Test
    void invalidArguments() {
        SoqlQuery<TestAccount> q = Soql.from(a);
        assertThatNullPointerException().isThrownBy(() -> Soql.from(null));
        assertThatIllegalArgumentException().isThrownBy(() -> Soql.from(new TestAccount_<TestAccount>(
                Path.root("Account").parent("Parent"))));
        assertThatNullPointerException().isThrownBy(() -> q.select(a.id, null));
        assertThatNullPointerException().isThrownBy(() -> q.where(null));
        assertThatNullPointerException().isThrownBy(() -> q.and(null));
        assertThatNullPointerException().isThrownBy(() -> q.orderBy(a.id.asc(), null));
    }
}

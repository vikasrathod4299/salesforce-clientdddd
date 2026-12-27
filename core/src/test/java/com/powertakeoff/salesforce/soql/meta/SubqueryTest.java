package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount_;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity_;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class SubqueryTest {

    private static final TestAccount_<TestAccount> a = TestAccount_.testAccount;
    private static final TestOpportunity_<TestOpportunity> o = TestOpportunity_.testOpportunity;

    @Test
    void simpleSubquery() {
        assertThat(a.opportunities().select(o.id, o.name).toSoql())
                .isEqualTo("(SELECT Id, Name FROM Opportunities)");
    }

    @Test
    void fullSubquery() {
        Subquery<TestAccount, TestOpportunity> sq = a.opportunities()
                .select(o.id, o.amount, o.owner().name)
                .where(o.amount.gt(new BigDecimal("1000")).and(o.stageName.ne("Closed Lost")))
                .orderBy(o.closeDate.desc().nullsLast())
                .orderBy(o.name.asc())
                .limit(5);
        assertThat(sq.toSoql()).isEqualTo("(SELECT Id, Amount, Owner.Name FROM Opportunities"
                + " WHERE Amount > 1000 AND StageName != 'Closed Lost'"
                + " ORDER BY CloseDate DESC NULLS LAST, Name ASC LIMIT 5)");
        assertThat(sq.relationshipName()).isEqualTo("Opportunities");
    }

    @Test
    void selectAllUsesChildRootFields() {
        assertThat(a.opportunities().selectAll(o).toSoql())
                .isEqualTo("(SELECT Id, Name, Amount, Probability, CloseDate, StageName FROM Opportunities)");
    }

    @Test
    void duplicateFieldsAreRemoved() {
        assertThat(a.opportunities().select(o.id, o.name, o.id).toSoql())
                .isEqualTo("(SELECT Id, Name FROM Opportunities)");
    }

    @Test
    void subqueryIsImmutable() {
        Subquery<TestAccount, TestOpportunity> base = a.opportunities().select(o.id);
        Subquery<TestAccount, TestOpportunity> limited = base.limit(1);
        base.where(o.name.eq("x"));
        base.orderBy(o.name.asc());
        assertThat(base.toSoql()).isEqualTo("(SELECT Id FROM Opportunities)");
        assertThat(limited.toSoql()).isEqualTo("(SELECT Id FROM Opportunities LIMIT 1)");
        assertThat(base.where(o.name.eq("a")).where(o.name.eq("b")).toSoql())
                .isEqualTo("(SELECT Id FROM Opportunities WHERE Name = 'b')");
    }

    @Test
    void subqueriesOnlyFromRoot() {
        ChildRelation<TestAccount, TestOpportunity> nested = a.parent().opportunities();
        assertThat(nested.parentPath().depth()).isEqualTo(1);
        assertThatIllegalStateException().isThrownBy(() -> nested.select(o.id))
                .withMessageContaining("Opportunities").withMessageContaining("only allowed from the query root");
        assertThatIllegalStateException().isThrownBy(() -> nested.selectAll(o));
    }

    @Test
    void invalidArguments() {
        ChildRelation<TestAccount, TestOpportunity> rel = a.opportunities();
        assertThat(rel.relationshipName()).isEqualTo("Opportunities");
        assertThat(rel.childDtoType()).isEqualTo(TestOpportunity.class);
        assertThatIllegalArgumentException().isThrownBy(rel::select);
        assertThatNullPointerException().isThrownBy(() -> rel.select(o.id, null));
        assertThatNullPointerException().isThrownBy(() -> rel.selectAll(null));
        assertThatIllegalArgumentException().isThrownBy(() -> rel.selectAll(new TestOpportunity_<>(
                Path.root("Opportunity").parent("Parent"))));
        assertThatIllegalArgumentException().isThrownBy(() -> rel.select(o.id).limit(-1));
        assertThatNullPointerException().isThrownBy(() -> rel.select(o.id).where(null));
        assertThatNullPointerException().isThrownBy(() -> rel.select(o.id).orderBy(o.id.asc(), null));
        assertThatNullPointerException().isThrownBy(() -> new ChildRelation<>(null, "X", TestOpportunity.class));
        assertThatNullPointerException().isThrownBy(() -> new ChildRelation<>(Path.root("A"), "X", null));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ChildRelation<>(Path.root("A"), "X Y", TestOpportunity.class));
    }

    @Test
    void wrongChildRootTypeRejected() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        ChildRelation<TestAccount, TestOpportunity> wrong =
                (ChildRelation) new ChildRelation<>(Path.root("Account"), "Opportunities", TestAccount.class);
        assertThatIllegalArgumentException().isThrownBy(() -> wrong.selectAll(o))
                .withMessageContaining("TestOpportunity");
    }
}

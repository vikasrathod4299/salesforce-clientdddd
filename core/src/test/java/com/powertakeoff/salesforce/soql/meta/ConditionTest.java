package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount_;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ConditionTest {

    private static final TestAccount_<TestAccount> a = TestAccount_.testAccount;
    private final Condition<TestAccount> x = a.name.eq("x");
    private final Condition<TestAccount> y = a.active.isTrue();
    private final Condition<TestAccount> z = a.numberOfEmployees.gt(5);
    private final Condition<TestAccount> w = a.id.eq("1");

    @Test
    void andChainIsFlat() {
        assertThat(x.and(y).and(z).toSoql()).isEqualTo("Name = 'x' AND Active__c = true AND NumberOfEmployees > 5");
        assertThat(x.and(y.and(z)).toSoql()).isEqualTo("Name = 'x' AND Active__c = true AND NumberOfEmployees > 5");
    }

    @Test
    void orChainIsFlat() {
        assertThat(x.or(y).or(z).toSoql()).isEqualTo("Name = 'x' OR Active__c = true OR NumberOfEmployees > 5");
    }

    @Test
    void mixedOperatorsAreParenthesised() {
        assertThat(x.and(y.or(z)).toSoql()).isEqualTo("Name = 'x' AND (Active__c = true OR NumberOfEmployees > 5)");
        assertThat(x.or(y).and(z).toSoql()).isEqualTo("(Name = 'x' OR Active__c = true) AND NumberOfEmployees > 5");
        assertThat(x.and(y).or(z.and(w)).toSoql())
                .isEqualTo("(Name = 'x' AND Active__c = true) OR (NumberOfEmployees > 5 AND Id = '1')");
        assertThat(x.or(y.and(z.or(w))).toSoql())
                .isEqualTo("Name = 'x' OR (Active__c = true AND (NumberOfEmployees > 5 OR Id = '1'))");
    }

    @Test
    void notWrapsItsOperand() {
        assertThat(Condition.not(x).toSoql()).isEqualTo("NOT (Name = 'x')");
        assertThat(Condition.not(x.or(y)).toSoql()).isEqualTo("NOT (Name = 'x' OR Active__c = true)");
        assertThat(Condition.not(x).and(y).toSoql()).isEqualTo("NOT (Name = 'x') AND Active__c = true");
        assertThat(x.or(Condition.not(y.and(z))).toSoql())
                .isEqualTo("Name = 'x' OR NOT (Active__c = true AND NumberOfEmployees > 5)");
        assertThat(Condition.not(Condition.not(x)).toSoql()).isEqualTo("NOT (NOT (Name = 'x'))");
    }

    @Test
    void betweenKeepsItsParenthesesInsideGroups() {
        assertThat(a.numberOfEmployees.between(1, 2).or(x).toSoql())
                .isEqualTo("(NumberOfEmployees >= 1 AND NumberOfEmployees <= 2) OR Name = 'x'");
    }

    @Test
    void allOfAndAnyOf() {
        assertThat(Condition.allOf(x, y, z).toSoql())
                .isEqualTo("Name = 'x' AND Active__c = true AND NumberOfEmployees > 5");
        assertThat(Condition.anyOf(x, Condition.allOf(y, z)).toSoql())
                .isEqualTo("Name = 'x' OR (Active__c = true AND NumberOfEmployees > 5)");
        assertThat(Condition.allOf(x)).isSameAs(x);
        assertThat(Condition.anyOf(x).toSoql()).isEqualTo("Name = 'x'");
    }

    @Test
    void conditionsAreImmutable() {
        Condition<TestAccount> base = x.and(y);
        Condition<TestAccount> extended = base.and(z);
        Condition<TestAccount> alternative = base.or(w);
        assertThat(base.toSoql()).isEqualTo("Name = 'x' AND Active__c = true");
        assertThat(extended.toSoql()).isEqualTo("Name = 'x' AND Active__c = true AND NumberOfEmployees > 5");
        assertThat(alternative.toSoql()).isEqualTo("(Name = 'x' AND Active__c = true) OR Id = '1'");
        assertThat(base).hasToString(base.toSoql());
    }

    @Test
    void invalidArguments() {
        assertThatNullPointerException().isThrownBy(() -> x.and(null));
        assertThatNullPointerException().isThrownBy(() -> x.or(null));
        assertThatNullPointerException().isThrownBy(() -> Condition.not(null));
        assertThatNullPointerException().isThrownBy(() -> Condition.allOf(x, null));
        assertThatNullPointerException().isThrownBy(() -> Condition.anyOf((Condition<TestAccount>[]) null));
        assertThatIllegalArgumentException().isThrownBy(Condition::allOf);
        assertThatIllegalArgumentException().isThrownBy(Condition::anyOf);
    }
}

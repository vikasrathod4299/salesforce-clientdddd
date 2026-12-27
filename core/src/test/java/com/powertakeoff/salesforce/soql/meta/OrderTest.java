package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount_;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderTest {

    private static final TestAccount_<TestAccount> a = TestAccount_.testAccount;

    @Test
    void rendering() {
        assertThat(a.name.asc().toSoql()).isEqualTo("Name ASC");
        assertThat(a.name.desc().toSoql()).isEqualTo("Name DESC");
        assertThat(a.name.asc().nullsFirst().toSoql()).isEqualTo("Name ASC NULLS FIRST");
        assertThat(a.owner().name.desc().nullsLast().toSoql()).isEqualTo("Owner.Name DESC NULLS LAST");
        assertThat(a.name.asc().nullsLast().nullsFirst().toSoql()).isEqualTo("Name ASC NULLS FIRST");
    }

    @Test
    void immutableAndComparable() {
        Order<TestAccount> asc = a.name.asc();
        Order<TestAccount> first = asc.nullsFirst();
        assertThat(asc.nulls()).isEqualTo(Order.Nulls.DEFAULT);
        assertThat(first.nulls()).isEqualTo(Order.Nulls.FIRST);
        assertThat(first.direction()).isEqualTo(Order.Direction.ASC);
        assertThat(first.field()).isEqualTo(a.name);
        assertThat(asc).isEqualTo(a.name.asc()).hasSameHashCodeAs(a.name.asc()).isNotEqualTo(first)
                .isNotEqualTo(a.name.desc());
        assertThat(first).hasToString("Name ASC NULLS FIRST");
    }
}

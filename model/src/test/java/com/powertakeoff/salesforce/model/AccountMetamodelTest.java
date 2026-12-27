package com.powertakeoff.salesforce.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.powertakeoff.salesforce.soql.Soql;
import com.powertakeoff.salesforce.soql.meta.DateLiteral;
import com.powertakeoff.salesforce.soql.meta.DateTimeField;
import com.powertakeoff.salesforce.soql.meta.IdField;
import com.powertakeoff.salesforce.soql.meta.StringField;

class AccountMetamodelTest {

    private final Account_<Account> a = Account_.account;

    @Test
    void rootMetamodelDescribesAccount() {
        assertThat(a.sobjectName()).isEqualTo("Account");
        assertThat(a.dtoType()).isEqualTo(Account.class);
        assertThat(a.path().isRoot()).isTrue();
        assertThat(a.id).isInstanceOf(IdField.class);
        assertThat(a.name).isInstanceOf(StringField.class);
        assertThat(a.type).isInstanceOf(StringField.class);
        assertThat(a.industry).isInstanceOf(StringField.class);
        assertThat(a.lastModifiedDate).isInstanceOf(DateTimeField.class);
        assertThat(a.fields()).extracting(f -> f.apiName())
                .containsExactly("Id", "Name", "Type", "Industry", "LastModifiedDate");
    }

    @Test
    void selectAllRendersEveryScalarField() {
        assertThat(Soql.from(a).selectAll().toSoql())
                .isEqualTo("SELECT Id, Name, Type, Industry, LastModifiedDate FROM Account");
    }

    @Test
    void rendersFilteredOrderedQuery() {
        String soql = Soql.from(a)
                .select(a.id, a.name, a.industry)
                .where(a.type.eq("Customer - Direct").and(a.industry.in("Banking", "Energy")))
                .orderBy(a.name.asc())
                .limit(200)
                .toSoql();

        assertThat(soql).isEqualTo("SELECT Id, Name, Industry FROM Account"
                + " WHERE Type = 'Customer - Direct' AND Industry IN ('Banking', 'Energy')"
                + " ORDER BY Name ASC LIMIT 200");
    }

    @Test
    void rendersDateTimeLiteralsAndEscapesValues() {
        OffsetDateTime since = OffsetDateTime.of(2024, 1, 1, 0, 0, 0, 0, ZoneOffset.ofHoursMinutes(5, 30));
        String soql = Soql.from(a)
                .select(a.id)
                .where(a.lastModifiedDate.ge(since)
                        .or(a.lastModifiedDate.eq(DateLiteral.lastNDays(7)))
                        .or(a.lastModifiedDate.lt(Instant.parse("2020-01-01T00:00:00Z"))))
                .and(a.name.contains("O'Brien_"))
                .toSoql();

        assertThat(soql).isEqualTo("SELECT Id FROM Account WHERE (LastModifiedDate >= 2024-01-01T00:00:00+05:30"
                + " OR LastModifiedDate = LAST_N_DAYS:7 OR LastModifiedDate < 2020-01-01T00:00:00Z)"
                + " AND Name LIKE '%O\\'Brien\\_%'");
    }

    @Test
    void rendersCountQueryWithSecurityMode() {
        assertThat(Soql.from(a).select(a.id).where(a.industry.isNotNull()).withUserMode().toCountSoql())
                .isEqualTo("SELECT COUNT() FROM Account WHERE Industry != null WITH USER_MODE");
    }

    @Test
    void recordHoldsValues() {
        OffsetDateTime now = OffsetDateTime.parse("2024-05-01T10:00:00Z");
        Account account = new Account("001", "Acme", "Customer", "Energy", now);

        assertThat(account.id()).isEqualTo("001");
        assertThat(account.name()).isEqualTo("Acme");
        assertThat(account.type()).isEqualTo("Customer");
        assertThat(account.industry()).isEqualTo("Energy");
        assertThat(account.lastModifiedDate()).isEqualTo(now);
    }
}

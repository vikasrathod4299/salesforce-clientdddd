package com.powertakeoff.salesforce.client.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.powertakeoff.salesforce.client.testmodel.Industry;
import com.powertakeoff.salesforce.client.testmodel.Region;
import com.powertakeoff.salesforce.client.testmodel.TestAccount;
import com.powertakeoff.salesforce.client.testmodel.TestContact;
import com.powertakeoff.salesforce.client.testmodel.TestOpportunity;
import com.powertakeoff.salesforce.soql.annotation.SChildren;
import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;
import com.powertakeoff.salesforce.soql.annotation.SValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SalesforceObjectMappersTest {

    private final ObjectMapper mapper = SalesforceObjectMappers.create();

    private static final String ACCOUNT_JSON = """
            {
              "attributes": {"type": "Account", "url": "/services/data/v62.0/sobjects/Account/001A"},
              "Id": "001A000001",
              "Name": "Acme",
              "AnnualRevenue": 1250000.50,
              "NumberOfEmployees": 120,
              "Industry": "Real Estate",
              "Regions__c": "North America;EMEA;Mars",
              "SLAExpirationDate__c": "2025-06-30",
              "LastModifiedDate": "2024-01-01T10:00:00.000+0000",
              "CreatedDate": "2023-12-31T23:30:00.000-0800",
              "SomethingElse__c": "ignored",
              "Owner": {
                "attributes": {"type": "User", "url": "/services/data/v62.0/sobjects/User/005A"},
                "Id": "005A000001",
                "Name": "Jane Admin",
                "Email": "jane@example.com",
                "IsActive": true,
                "Manager": null
              },
              "Opportunities": {
                "totalSize": 2,
                "done": true,
                "records": [
                  {"attributes": {"type": "Opportunity"}, "Id": "006A1", "Name": "Big deal", "Amount": 5000,
                   "CloseDate": "2024-03-31", "StageName": "Prospecting"},
                  {"attributes": {"type": "Opportunity"}, "Id": "006A2", "Name": "Small deal", "Amount": null,
                   "CloseDate": null, "StageName": "Closed Won"}
                ]
              }
            }
            """;

    @Test
    void mapsRecordWithParentChildrenPicklistsAndDatetimes() throws Exception {
        TestAccount account = mapper.readValue(ACCOUNT_JSON, TestAccount.class);

        assertThat(account.id()).isEqualTo("001A000001");
        assertThat(account.name()).isEqualTo("Acme");
        assertThat(account.annualRevenue()).isEqualByComparingTo(new BigDecimal("1250000.50"));
        assertThat(account.numberOfEmployees()).isEqualTo(120);
        assertThat(account.industry()).isEqualTo(Industry.REAL_ESTATE);
        assertThat(account.regions()).containsExactly(Region.NORTH_AMERICA, Region.EMEA, Region.UNKNOWN);
        assertThat(account.slaExpirationDate()).isEqualTo(LocalDate.of(2025, 6, 30));
        assertThat(account.lastModifiedDate()).isEqualTo(OffsetDateTime.of(2024, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC));
        assertThat(account.createdDate()).isEqualTo(Instant.parse("2024-01-01T07:30:00Z"));
        assertThat(account.owner().name()).isEqualTo("Jane Admin");
        assertThat(account.owner().isActive()).isTrue();
        assertThat(account.owner().manager()).isNull();
        assertThat(account.opportunities()).hasSize(2);
        assertThat(account.opportunities().get(0).getName()).isEqualTo("Big deal");
        assertThat(account.opportunities().get(0).getAmount()).isEqualByComparingTo("5000");
        assertThat(account.opportunities().get(1).getAmount()).isNull();
        assertThatThrownBy(() -> account.opportunities().add(new TestOpportunity()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> account.regions().add(Region.APAC))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void nullChildRelationshipBecomesEmptyListAndAbsentStaysNull() throws Exception {
        TestAccount withNull = mapper.readValue("{\"Id\":\"001\",\"Opportunities\":null}", TestAccount.class);
        assertThat(withNull.opportunities()).isEmpty();

        TestAccount absent = mapper.readValue("{\"Id\":\"001\"}", TestAccount.class);
        assertThat(absent.opportunities()).isNull();
        assertThat(absent.owner()).isNull();
        assertThat(absent.regions()).isNull();
    }

    @Test
    void childWrapperWithoutRecordsOrAsBareArrayIsAccepted() throws Exception {
        TestAccount noRecords = mapper.readValue(
                "{\"Opportunities\":{\"totalSize\":0,\"done\":true,\"records\":null}}", TestAccount.class);
        assertThat(noRecords.opportunities()).isEmpty();

        TestAccount bareArray = mapper.readValue("{\"Opportunities\":[{\"Id\":\"006X\"}]}", TestAccount.class);
        assertThat(bareArray.opportunities()).extracting(TestOpportunity::getId).containsExactly("006X");
    }

    @Test
    void selfReferencingAndMutuallyRecursiveChildrenDeserialize() throws Exception {
        SelfAccount root = mapper.readValue("""
                {"Id":"001A","Parent":{"Id":"001P"},
                 "ChildAccounts":{"totalSize":1,"done":true,"records":[
                   {"Id":"001B","ChildAccounts":{"totalSize":1,"done":true,"records":[{"Id":"001C"}]}}]}}
                """, SelfAccount.class);
        assertThat(root.id()).isEqualTo("001A");
        assertThat(root.parent().id()).isEqualTo("001P");
        assertThat(root.kids()).extracting(SelfAccount::id).containsExactly("001B");
        assertThat(root.kids().get(0).kids()).extracting(SelfAccount::id).containsExactly("001C");
        assertThat(mapper.readValue("{\"Id\":\"x\"}", SelfAccount.class).kids()).isNull();

        SelfPojo pojo = mapper.readValue("{\"Id\":\"p\",\"Kids\":{\"records\":[{\"Id\":\"q\"}]}}",
                SelfPojo.class);
        assertThat(pojo.kids).extracting(k -> k.id).containsExactly("q");

        MutualA a = mapper.readValue("{\"Id\":\"a\",\"Bs\":{\"records\":[{\"Id\":\"b\",\"As\":"
                + "{\"records\":[{\"Id\":\"a2\"}]}}]}}", MutualA.class);
        assertThat(a.bs().get(0).as()).extracting(MutualA::id).containsExactly("a2");
    }

    @Test
    void paginatedChildRelationshipIsRejectedInsteadOfTruncated() {
        assertThatThrownBy(() -> mapper.readValue("""
                {"Opportunities":{"totalSize":2500,"done":false,
                 "nextRecordsUrl":"/services/data/v62.0/query/01gX-2000","records":[{"Id":"006A"}]}}
                """, TestAccount.class))
                .isInstanceOf(com.fasterxml.jackson.databind.JsonMappingException.class)
                .hasMessageContaining("paginated");
        assertThatThrownBy(() -> mapper.readValue(
                "{\"Opportunities\":{\"records\":[],\"nextRecordsUrl\":\"/q/01g-2000\"}}", TestAccount.class))
                .hasMessageContaining("paginated");
    }

    @Test
    void numericPicklistStringsAreNeverReadAsOrdinals() throws Exception {
        assertThat(mapper.readValue("{\"Industry\":\"0\"}", TestAccount.class).industry())
                .isEqualTo(Industry.UNKNOWN);
        assertThat(mapper.readValue("{\"Industry\":\"1\"}", TestAccount.class).industry())
                .isEqualTo(Industry.UNKNOWN);
        assertThat(mapper.readValue("{\"Priority\":\"0\"}", Ticket.class).priority()).isEqualTo(Prio.UNKNOWN);
        assertThat(mapper.readValue("{\"Priority\":\"2\"}", Ticket.class).priority()).isEqualTo(Prio.P2);
        assertThat(mapper.readValue("{\"Priority\":null}", Ticket.class).priority()).isNull();
        assertThatThrownBy(() -> mapper.readValue("{\"Priority\":2}", Ticket.class))
                .isInstanceOf(com.fasterxml.jackson.databind.JsonMappingException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"Strict\":\"nope\"}", Ticket.class))
                .isInstanceOf(InvalidFormatException.class);
        assertThat(mapper.readValue("{\"Strict\":\"A\"}", Ticket.class).strict()).isEqualTo(Strict.A);
    }

    @SObject("Account")
    record SelfAccount(@SField("Id") String id, @SParent("Parent") SelfAccount parent,
                       @SChildren("ChildAccounts") List<SelfAccount> kids) {
    }

    @SObject("Thing__c")
    static final class SelfPojo {
        @SField("Id") String id;
        @SChildren("Kids") List<SelfPojo> kids;
    }

    @SObject("A__c")
    record MutualA(@SField("Id") String id, @SChildren("Bs") List<MutualB> bs) {
    }

    @SObject("B__c")
    record MutualB(@SField("Id") String id, @SChildren("As") List<MutualA> as) {
    }

    enum Prio { @SValue("1") P1, @SValue("2") P2, @SValue("3") P3, UNKNOWN }

    enum Strict { A, B }

    @SObject("Case")
    record Ticket(@SField("Priority") Prio priority, @SField("Strict") Strict strict) {
    }

    @Test
    void childWrapperRejectsScalar() {
        assertThatThrownBy(() -> mapper.readValue("{\"Opportunities\":\"x\"}", TestAccount.class))
                .isInstanceOf(com.fasterxml.jackson.databind.JsonMappingException.class);
    }

    @Test
    void unknownPicklistValueMapsToUnknownAndSValueAndNameBothResolve() throws Exception {
        assertThat(mapper.readValue("{\"Industry\":\"Underwater Basket Weaving\"}", TestAccount.class).industry())
                .isEqualTo(Industry.UNKNOWN);
        assertThat(mapper.readValue("{\"Industry\":\"Technology\"}", TestAccount.class).industry())
                .isEqualTo(Industry.TECHNOLOGY);
        assertThat(mapper.readValue("{\"Industry\":\"ENERGY\"}", TestAccount.class).industry())
                .isEqualTo(Industry.ENERGY);
        // the Java constant name is not the API value when @SValue is present
        assertThat(mapper.readValue("{\"Industry\":\"TECHNOLOGY\"}", TestAccount.class).industry())
                .isEqualTo(Industry.UNKNOWN);
        assertThat(mapper.readValue("{\"Industry\":null}", TestAccount.class).industry()).isNull();
    }

    @Test
    void enumsSerializeAsSValue() throws Exception {
        assertThat(mapper.writeValueAsString(Industry.REAL_ESTATE)).isEqualTo("\"Real Estate\"");
        assertThat(mapper.writeValueAsString(Industry.ENERGY)).isEqualTo("\"ENERGY\"");
    }

    @Test
    void multiPicklistAcceptsArrayAndEmptyString() throws Exception {
        assertThat(mapper.readValue("{\"Regions__c\":[\"APAC\",\"EMEA\"]}", TestAccount.class).regions())
                .containsExactly(Region.APAC, Region.EMEA);
        assertThat(mapper.readValue("{\"Regions__c\":\"\"}", TestAccount.class).regions()).isEmpty();
        assertThat(mapper.readValue("{\"Regions__c\":null}", TestAccount.class).regions()).isNull();
    }

    @Test
    void pojoUsesSettersWhenPresentAndFieldsOtherwise() throws Exception {
        TestOpportunity opp = mapper.readValue("""
                {"attributes":{"type":"Opportunity"},"Id":"006A","Name":"Deal","Amount":12.5,
                 "CloseDate":"2024-02-29","StageName":"Negotiation",
                 "Account":{"attributes":{"type":"Account"},"Id":"001A","Name":"Acme"},
                 "displayName":"must be ignored","DisplayName":"also ignored"}
                """, TestOpportunity.class);

        assertThat(opp.getId()).isEqualTo("006A");
        assertThat(opp.getName()).isEqualTo("Deal");
        assertThat(opp.getAmount()).isEqualByComparingTo("12.5");
        assertThat(opp.getCloseDate()).isEqualTo(LocalDate.of(2024, 2, 29));
        assertThat(opp.getStageName()).isEqualTo("Negotiation");
        assertThat(opp.getAccount().name()).isEqualTo("Acme");
        assertThat(opp.getDisplayName()).isNull();
        assertThat(opp.setterCalls()).isEqualTo(4);
    }

    @Test
    void unannotatedRecordComponentIsIgnored() throws Exception {
        TestContact contact = mapper.readValue("{\"Id\":\"003A\",\"LastName\":\"Doe\",\"notMapped\":\"x\"}",
                TestContact.class);
        assertThat(contact).isEqualTo(new TestContact("003A", "Doe", null));
    }

    @Test
    void serializesUsingApiNamesOnly() throws Exception {
        TestOpportunity opp = new TestOpportunity();
        opp.setName("Deal");
        opp.setDisplayName("hidden");
        @SuppressWarnings("unchecked")
        Map<String, Object> json = mapper.convertValue(opp, Map.class);
        assertThat(json).containsEntry("Name", "Deal").doesNotContainKeys("name", "displayName", "DisplayName");
    }

    @ParameterizedTest
    @CsvSource({
            "2024-01-01T10:00:00.000+0000, 2024-01-01T10:00:00Z",
            "2024-01-01T10:00:00Z, 2024-01-01T10:00:00Z",
            "2024-01-01T10:00:00.123+05:30, 2024-01-01T04:30:00.123Z",
            "2024-01-01T10:00:00-0800, 2024-01-01T18:00:00Z"})
    void parsesSalesforceDatetimeVariants(String text, String expectedInstant) throws Exception {
        TestAccount account = mapper.readValue("{\"LastModifiedDate\":\"" + text + "\",\"CreatedDate\":\"" + text
                + "\"}", TestAccount.class);
        assertThat(account.lastModifiedDate().toInstant()).isEqualTo(Instant.parse(expectedInstant));
        assertThat(account.createdDate()).isEqualTo(Instant.parse(expectedInstant));
    }

    @Test
    void keepsTheOffsetOfDatetimes() throws Exception {
        TestAccount account = mapper.readValue("{\"LastModifiedDate\":\"2024-01-01T10:00:00.000+0530\"}",
                TestAccount.class);
        assertThat(account.lastModifiedDate().getOffset()).isEqualTo(ZoneOffset.ofHoursMinutes(5, 30));
    }

    @Test
    void rejectsDatetimeWithoutOffsetAndBlankBecomesNull() throws Exception {
        assertThatThrownBy(() -> mapper.readValue("{\"LastModifiedDate\":\"2024-01-01T10:00:00\"}",
                TestAccount.class)).isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"LastModifiedDate\":123}", TestAccount.class))
                .isInstanceOf(com.fasterxml.jackson.databind.JsonMappingException.class);
        assertThat(mapper.readValue("{\"LastModifiedDate\":\"  \"}", TestAccount.class).lastModifiedDate()).isNull();
    }

    @Test
    void nonSObjectTypesUseDefaultMapping() throws Exception {
        record Plain(String name, List<String> tags) {
        }
        Plain plain = mapper.readValue("{\"name\":\"x\",\"tags\":[\"a\"],\"extra\":1}", Plain.class);
        assertThat(plain).isEqualTo(new Plain("x", List.of("a")));
    }

    @Test
    void createReturnsIndependentMappers() {
        assertThat(SalesforceObjectMappers.create()).isNotSameAs(SalesforceObjectMappers.create());
    }

    @Test
    void dateTimeHelpersParseAndValidate() {
        assertThat(SalesforceDateTimes.parseInstant("2024-01-01T10:00:00.000+0000"))
                .isEqualTo(Instant.parse("2024-01-01T10:00:00Z"));
        assertThatThrownBy(() -> SalesforceDateTimes.parseOffsetDateTime(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(Set.of(SalesforceDateTimes.parseOffsetDateTime(" 2024-01-01T10:00:00Z ")))
                .containsExactly(OffsetDateTime.of(2024, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC));
    }
}

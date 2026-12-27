package com.powertakeoff.salesforce.client.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.powertakeoff.salesforce.client.exception.SalesforceApiException;
import com.powertakeoff.salesforce.client.testmodel.TestAccount;
import org.junit.jupiter.api.Test;

class SalesforceJsonReaderTest {

    private final SalesforceJsonReader reader = new SalesforceJsonReader();

    @Test
    void readsQueryPage() {
        QueryPage<TestAccount> page = reader.readQueryPage("""
                {"totalSize":3,"done":false,"nextRecordsUrl":"/services/data/v62.0/query/01gA-2000",
                 "records":[{"attributes":{"type":"Account"},"Id":"001A","Name":"Acme"}]}
                """, TestAccount.class);
        assertThat(page.totalSize()).isEqualTo(3);
        assertThat(page.done()).isFalse();
        assertThat(page.nextRecordsUrl()).isEqualTo("/services/data/v62.0/query/01gA-2000");
        assertThat(page.records()).extracting(TestAccount::name).containsExactly("Acme");
    }

    @Test
    void missingRecordsBecomeEmpty() {
        QueryPage<TestAccount> page = reader.readQueryPage("{\"totalSize\":0,\"done\":true}", TestAccount.class);
        assertThat(page.records()).isEmpty();
        assertThat(page.nextRecordsUrl()).isNull();
    }

    @Test
    void readsTotalSize() {
        assertThat(reader.readTotalSize("{\"totalSize\":42,\"done\":true,\"records\":[]}")).isEqualTo(42);
        assertThatThrownBy(() -> reader.readTotalSize("{\"done\":true}"))
                .isInstanceOf(SalesforceApiException.class).hasMessageContaining("totalSize");
        assertThatThrownBy(() -> reader.readTotalSize("not json"))
                .isInstanceOf(SalesforceApiException.class);
    }

    @Test
    void mappingFailureNamesPathButNotTheValue() {
        String secret = "2024-13-99Tsecret";
        assertThatThrownBy(() -> reader.readQueryPage("{\"totalSize\":1,\"done\":true,\"records\":[{\"Id\":\"1\","
                + "\"LastModifiedDate\":\"" + secret + "\"}]}", TestAccount.class))
                .isInstanceOf(SalesforceApiException.class)
                .hasMessageContaining("records[0].LastModifiedDate")
                .hasMessageNotContaining(secret)
                .satisfies(e -> assertThat(((SalesforceApiException) e).status()).isZero());
    }

    @Test
    void rejectsBlankAndNullBodies() {
        assertThatThrownBy(() -> reader.read("  ", TestAccount.class)).isInstanceOf(SalesforceApiException.class);
        assertThatThrownBy(() -> reader.read("null", TestAccount.class)).isInstanceOf(SalesforceApiException.class);
        assertThatThrownBy(() -> reader.read(null, TestAccount.class)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> reader.read("{}", null)).isInstanceOf(NullPointerException.class);
    }
}

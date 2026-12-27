package com.powertakeoff.salesforce.client.soql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class QueryOptionsTest {

    @Test
    void defaults() {
        assertThat(QueryOptions.defaults()).isEqualTo(new QueryOptions(0, 16_000));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 200, 1000, 2000})
    void acceptsValidBatchSizes(int batchSize) {
        assertThat(new QueryOptions(batchSize, 1).batchSize()).isEqualTo(batchSize);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 1, 199, 2001})
    void rejectsInvalidBatchSizes(int batchSize) {
        assertThatThrownBy(() -> new QueryOptions(batchSize, 16_000))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("batchSize");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -5})
    void rejectsNonPositiveWarnUrlLength(int length) {
        assertThatThrownBy(() -> new QueryOptions(0, length))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("warnUrlLength");
    }
}

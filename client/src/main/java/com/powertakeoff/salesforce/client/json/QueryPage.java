package com.powertakeoff.salesforce.client.json;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.lang.Nullable;

/**
 * One page of a SOQL query response.
 *
 * @param totalSize      total number of rows matched by the query (across all pages)
 * @param done           {@code true} if this is the last page
 * @param nextRecordsUrl path of the next page, or {@code null} on the last page
 * @param records        the rows of this page (unmodifiable, never {@code null})
 * @param <T>            the row type
 */
public record QueryPage<T>(long totalSize, boolean done, @Nullable String nextRecordsUrl, List<T> records) {

    /** Normalises a missing {@code records} array to an empty list and copies it. */
    public QueryPage {
        records = records == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(records));
    }
}

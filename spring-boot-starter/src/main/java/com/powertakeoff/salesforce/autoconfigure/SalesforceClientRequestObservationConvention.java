package com.powertakeoff.salesforce.autoconfigure;

import io.micrometer.common.KeyValue;

import org.springframework.http.client.observation.ClientRequestObservationContext;
import org.springframework.http.client.observation.DefaultClientRequestObservationConvention;

/**
 * Client request observation convention for Salesforce calls that drops the query string from the high-cardinality
 * {@code http.url} key value.
 *
 * <p>Salesforce queries travel as {@code ?q=<SOQL>}, and SOQL literal values may contain PII. The default convention
 * records the full request URI, which tracing then exports with every span; this convention records only scheme,
 * host and path. All other key values are those of {@link DefaultClientRequestObservationConvention}.
 */
public class SalesforceClientRequestObservationConvention extends DefaultClientRequestObservationConvention {

    /** Default observation name, matching Spring Boot's {@code management.observations.http.client.requests.name}. */
    public static final String DEFAULT_NAME = "http.client.requests";

    /** Creates the convention with the {@link #DEFAULT_NAME default name}. */
    public SalesforceClientRequestObservationConvention() {
        this(DEFAULT_NAME);
    }

    /** @param name observation name */
    public SalesforceClientRequestObservationConvention(String name) {
        super(name);
    }

    @Override
    protected KeyValue requestUri(ClientRequestObservationContext context) {
        KeyValue uri = super.requestUri(context);
        String value = uri.getValue();
        int query = value.indexOf('?');
        return query < 0 ? uri : KeyValue.of(uri.getKey(), value.substring(0, query));
    }
}

package com.powertakeoff.salesforce.autoconfigure;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import java.util.ArrayList;
import java.util.List;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

/** WireMock stubs of the Salesforce token, describe and query endpoints. */
final class SalesforceStubs {

    static final String TOKEN_PATH = "/services/oauth2/token";
    static final String QUERY_PATH = "/services/data/v62.0/query";
    static final String ACCOUNT_DESCRIBE_PATH = "/services/data/v62.0/sobjects/Account/describe";

    private SalesforceStubs() {
    }

    static String tokenUrl(WireMockExtension sf) {
        return sf.baseUrl() + TOKEN_PATH;
    }

    static String tokenJson(WireMockExtension sf, String token) {
        return "{\"access_token\":\"" + token + "\",\"instance_url\":\"" + sf.baseUrl()
                + "\",\"id\":\"https://login.salesforce.com/id/00D/005\",\"token_type\":\"Bearer\","
                + "\"issued_at\":\"1704067200000\",\"signature\":\"sig\"}";
    }

    static void stubToken(WireMockExtension sf, String token) {
        sf.stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(okJson(tokenJson(sf, token))));
    }

    static void stubTokenFailure(WireMockExtension sf) {
        sf.stubFor(post(urlEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":\"invalid_client\",\"error_description\":\"invalid client credentials\"}")));
    }

    /** Describe of Account matching the model exactly. */
    static void stubAccountDescribe(WireMockExtension sf) {
        stubAccountDescribe(sf, List.of("Id:id", "Name:string", "Type:picklist", "Industry:picklist",
                "LastModifiedDate:datetime"));
    }

    /** Describe of Account where {@code Industry} is missing (drift). */
    static void stubDriftedAccountDescribe(WireMockExtension sf) {
        stubAccountDescribe(sf, List.of("Id:id", "Name:string", "Type:picklist", "LastModifiedDate:datetime"));
    }

    private static void stubAccountDescribe(WireMockExtension sf, List<String> fields) {
        List<String> json = new ArrayList<>();
        for (String f : fields) {
            String[] parts = f.split(":");
            json.add("{\"name\":\"" + parts[0] + "\",\"type\":\"" + parts[1] + "\",\"label\":\"" + parts[0]
                    + "\",\"filterable\":true,\"sortable\":true,\"nillable\":true,\"relationshipName\":null,"
                    + "\"referenceTo\":[],\"picklistValues\":[]}");
        }
        sf.stubFor(get(urlEqualTo(ACCOUNT_DESCRIBE_PATH)).willReturn(okJson("{\"name\":\"Account\",\"queryable\":true,"
                + "\"fields\":[" + String.join(",", json) + "],\"childRelationships\":[]}")));
    }
}

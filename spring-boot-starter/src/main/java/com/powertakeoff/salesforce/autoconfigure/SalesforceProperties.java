package com.powertakeoff.salesforce.autoconfigure;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.lang.Nullable;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration of the Salesforce SOQL client, bound from {@code salesforce.*}.
 *
 * <p>Type-specific requirements (for example {@code salesforce.auth.token-url} for the client-credentials flow) are
 * checked at startup by {@link ValidSalesforceProperties}; each failure names the missing or invalid property.
 *
 * @param apiVersion REST API version, e.g. v62.0
 * @param auth       OAuth settings
 * @param query      SoqlTemplate settings
 * @param http       HTTP client settings
 * @param validation schema drift validation settings
 */
@ConfigurationProperties("salesforce")
@Validated
@ValidSalesforceProperties
public record SalesforceProperties(
        @DefaultValue("v62.0") @NotBlank String apiVersion,
        @DefaultValue @NotNull @Valid Auth auth,
        @DefaultValue @NotNull @Valid Query query,
        @DefaultValue @NotNull @Valid Http http,
        @DefaultValue @NotNull @Valid Validation validation) {

    /** Token endpoint used by the password flow when {@code salesforce.auth.token-url} is not set. */
    public static final URI DEFAULT_PASSWORD_TOKEN_URL = URI.create("https://login.salesforce.com/services/oauth2/token");

    /** The OAuth flow used to obtain access tokens. */
    public enum AuthType {
        /** OAuth 2.0 Client Credentials ({@code client-credentials}); requires the org's My Domain token URL. */
        CLIENT_CREDENTIALS,
        /** OAuth 2.0 Username-Password ({@code password}), optionally with a security token. */
        PASSWORD
    }

    /** What the startup schema validation does with the report. */
    public enum ValidationMode {
        /** Abort startup when the report has errors (or validation cannot run). */
        FAIL,
        /** Log the report (or the failure to produce it) and continue. */
        WARN,
        /** Skip startup validation. */
        OFF
    }

    /**
     * OAuth settings ({@code salesforce.auth.*}). {@link #toString()} never prints secrets.
     *
     * @param type          the OAuth flow; required unless the application defines its own
     *                      SalesforceAuthProvider bean
     * @param tokenUrl      token endpoint; required for client-credentials, defaults to
     *                      https://login.salesforce.com/services/oauth2/token for password
     * @param clientId      connected app consumer key
     * @param clientSecret  connected app consumer secret
     * @param username      integration user name (password flow)
     * @param password      integration user password (password flow)
     * @param securityToken security token appended to the password (password flow; optional if the IP is trusted)
     * @param tokenTtl      token lifetime for proactive refresh; unset means refresh only on 401
     * @param refreshSkew   how long before token-ttl elapses to refresh proactively
     */
    public record Auth(
            @Nullable AuthType type,
            @Nullable URI tokenUrl,
            @Nullable String clientId,
            @Nullable String clientSecret,
            @Nullable String username,
            @Nullable String password,
            @Nullable String securityToken,
            @Nullable Duration tokenTtl,
            @DefaultValue("60s") @NotNull Duration refreshSkew) {

        /**
         * Returns the token URL to use: {@link #tokenUrl()} if set, otherwise {@link #DEFAULT_PASSWORD_TOKEN_URL}
         * for the password flow.
         *
         * @return the token URL, or {@code null} if none is configured and the flow has no default
         */
        @Nullable
        public URI effectiveTokenUrl() {
            if (tokenUrl != null) {
                return tokenUrl;
            }
            return type == AuthType.PASSWORD ? DEFAULT_PASSWORD_TOKEN_URL : null;
        }

        @Override
        public String toString() {
            return "Auth[type=" + type + ", tokenUrl=" + tokenUrl + ", clientId=" + clientId
                    + ", clientSecret=" + mask(clientSecret) + ", username=" + username
                    + ", password=" + mask(password) + ", securityToken=" + mask(securityToken)
                    + ", tokenTtl=" + tokenTtl + ", refreshSkew=" + refreshSkew + "]";
        }

        private static String mask(@Nullable String secret) {
            return secret == null ? "null" : "******";
        }
    }

    /**
     * {@code SoqlTemplate} settings ({@code salesforce.query.*}).
     *
     * @param batchSize     rows per page (200..2000), or 0 for the server default
     * @param warnUrlLength log a WARN when an encoded query URL is longer than this
     */
    public record Query(
            @DefaultValue("0") int batchSize,
            @DefaultValue("16000") @Positive int warnUrlLength) {
    }

    /**
     * HTTP client settings ({@code salesforce.http.*}), applied to a clone of Boot's {@code RestClient.Builder}.
     *
     * @param connectTimeout connection timeout
     * @param readTimeout    read timeout
     */
    public record Http(
            @DefaultValue("10s") @NotNull Duration connectTimeout,
            @DefaultValue("60s") @NotNull Duration readTimeout) {
    }

    /**
     * Schema drift validation settings ({@code salesforce.validation.*}).
     *
     * @param mode   what startup validation does
     * @param health Actuator health indicator settings
     */
    public record Validation(
            @DefaultValue("warn") @NotNull ValidationMode mode,
            @DefaultValue @NotNull @Valid Health health) {
    }

    /**
     * Health indicator settings ({@code salesforce.validation.health.*}).
     *
     * @param enabled whether to register the salesforceSchema health indicator (requires Actuator)
     */
    public record Health(@DefaultValue("false") boolean enabled) {
    }
}

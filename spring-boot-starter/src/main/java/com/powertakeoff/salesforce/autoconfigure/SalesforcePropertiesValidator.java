package com.powertakeoff.salesforce.autoconfigure;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import com.powertakeoff.salesforce.autoconfigure.SalesforceProperties.Auth;
import com.powertakeoff.salesforce.autoconfigure.SalesforceProperties.AuthType;
import com.powertakeoff.salesforce.client.soql.QueryOptions;

import org.springframework.lang.Nullable;

/**
 * Validator behind {@link ValidSalesforceProperties}. Messages always name the full property key so that the startup
 * failure is actionable without reading the code. Never includes secret values.
 */
public final class SalesforcePropertiesValidator
        implements ConstraintValidator<ValidSalesforceProperties, SalesforceProperties> {

    /** Creates the validator (instantiated by Bean Validation). */
    public SalesforcePropertiesValidator() {
    }

    @Override
    public boolean isValid(@Nullable SalesforceProperties properties, ConstraintValidatorContext context) {
        if (properties == null) {
            return true;
        }
        Violations violations = new Violations(context);
        if (properties.auth() != null) {
            validateAuth(properties.auth(), violations);
        }
        if (properties.query() != null) {
            int batchSize = properties.query().batchSize();
            if (batchSize != 0 && (batchSize < QueryOptions.MIN_BATCH_SIZE || batchSize > QueryOptions.MAX_BATCH_SIZE)) {
                violations.add("query", "batchSize", "salesforce.query.batch-size must be 0 (server default) or between "
                        + QueryOptions.MIN_BATCH_SIZE + " and " + QueryOptions.MAX_BATCH_SIZE + ", was " + batchSize);
            }
        }
        if (properties.http() != null) {
            requirePositive(properties.http().connectTimeout(), "http", "connectTimeout",
                    "salesforce.http.connect-timeout", violations);
            requirePositive(properties.http().readTimeout(), "http", "readTimeout",
                    "salesforce.http.read-timeout", violations);
        }
        return violations.none();
    }

    private static void validateAuth(Auth auth, Violations violations) {
        AuthType type = auth.type();
        if (type != null) {
            String when = " when salesforce.auth.type=" + type.name().toLowerCase(Locale.ROOT).replace('_', '-');
            if (type == AuthType.CLIENT_CREDENTIALS && auth.tokenUrl() == null) {
                violations.add("auth", "tokenUrl", "salesforce.auth.token-url must be set" + when
                        + " (use the org's My Domain URL, e.g. https://<my-domain>.my.salesforce.com/services/oauth2/token)");
            }
            requireText(auth.clientId(), "clientId", "salesforce.auth.client-id", when, violations);
            requireText(auth.clientSecret(), "clientSecret", "salesforce.auth.client-secret", when, violations);
            if (type == AuthType.PASSWORD) {
                requireText(auth.username(), "username", "salesforce.auth.username", when, violations);
                requireText(auth.password(), "password", "salesforce.auth.password", when, violations);
            }
        }
        URI tokenUrl = auth.tokenUrl();
        if (tokenUrl != null && !isHttpUrl(tokenUrl)) {
            violations.add("auth", "tokenUrl",
                    "salesforce.auth.token-url must be an absolute http(s) URL, was '" + tokenUrl + "'");
        }
        Duration skew = auth.refreshSkew();
        if (skew != null && skew.isNegative()) {
            violations.add("auth", "refreshSkew", "salesforce.auth.refresh-skew must not be negative, was " + skew);
        }
        Duration ttl = auth.tokenTtl();
        if (ttl != null) {
            if (ttl.isNegative() || ttl.isZero()) {
                violations.add("auth", "tokenTtl", "salesforce.auth.token-ttl must be positive, was " + ttl);
            } else if (skew != null && skew.compareTo(ttl) >= 0) {
                violations.add("auth", "tokenTtl", "salesforce.auth.token-ttl (" + ttl
                        + ") must be longer than salesforce.auth.refresh-skew (" + skew + ")");
            }
        }
    }

    private static boolean isHttpUrl(URI uri) {
        String scheme = uri.getScheme();
        return uri.isAbsolute() && uri.getHost() != null
                && ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme));
    }

    private static void requireText(@Nullable String value, String field, String key, String when,
            Violations violations) {
        if (value == null || value.isBlank()) {
            violations.add("auth", field, key + " must be set" + when);
        }
    }

    private static void requirePositive(@Nullable Duration value, String group, String field, String key,
            Violations violations) {
        if (value != null && (value.isNegative() || value.isZero())) {
            violations.add(group, field, key + " must be positive, was " + value);
        }
    }

    /** Collects violations as property-node errors so Boot reports the exact property key. */
    private static final class Violations {

        private final ConstraintValidatorContext context;
        private boolean any;

        Violations(ConstraintValidatorContext context) {
            this.context = context;
        }

        void add(String group, String field, String message) {
            if (!any) {
                context.disableDefaultConstraintViolation();
                any = true;
            }
            // Escape message-interpolation metacharacters so values are rendered literally.
            String template = message.replace("\\", "\\\\").replace("{", "\\{").replace("}", "\\}")
                    .replace("$", "\\$");
            context.buildConstraintViolationWithTemplate(template)
                    .addPropertyNode(group).addPropertyNode(field)
                    .addConstraintViolation();
        }

        boolean none() {
            return !any;
        }
    }
}

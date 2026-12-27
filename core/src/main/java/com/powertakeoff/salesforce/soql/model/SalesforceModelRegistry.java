package com.powertakeoff.salesforce.soql.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;

/**
 * Immutable index of every known {@code @SObject} DTO, usually assembled from all
 * {@link SalesforceModel} providers on the class path.
 *
 * <p>A DTO class may appear only once. The same sObject name on different DTOs is allowed, because
 * two DTOs may project the same object.
 */
public final class SalesforceModelRegistry {

    private static final System.Logger LOG = System.getLogger(SalesforceModelRegistry.class.getName());
    private static final String SERVICE_FILE = "META-INF/services/" + SalesforceModel.class.getName();

    private final List<SObjectDescriptor> sobjects;
    private final Map<Class<?>, SObjectDescriptor> byDtoType;

    private SalesforceModelRegistry(List<SObjectDescriptor> sobjects, Map<Class<?>, SObjectDescriptor> byDtoType) {
        this.sobjects = sobjects;
        this.byDtoType = byDtoType;
    }

    /**
     * Loads all providers with the thread context class loader (falling back to this class's loader).
     *
     * @return the registry
     * @throws IllegalStateException if two providers describe the same DTO class
     */
    public static SalesforceModelRegistry load() {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        return load(cl != null ? cl : SalesforceModelRegistry.class.getClassLoader());
    }

    /**
     * Loads all providers visible to {@code classLoader}.
     *
     * @param classLoader the class loader to search
     * @return the registry
     * @throws IllegalStateException if two providers describe the same DTO class
     */
    public static SalesforceModelRegistry load(ClassLoader classLoader) {
        Objects.requireNonNull(classLoader, "classLoader");
        duplicateProviders(classLoader).forEach((provider, urls) -> LOG.log(System.Logger.Level.WARNING,
                "SalesforceModel provider {0} is listed by several service files {1}; only one class of that name "
                        + "can be loaded, so the @SObject DTOs of the others are missing from the registry. "
                        + "Recompile them with the current SOQL metamodel processor or set -Asoql.registry.class",
                provider, urls));
        List<SObjectDescriptor> all = new ArrayList<>();
        for (SalesforceModel model : ServiceLoader.load(SalesforceModel.class, classLoader)) {
            List<SObjectDescriptor> provided = Objects.requireNonNull(model.sobjects(),
                    () -> model.getClass().getName() + ".sobjects() returned null");
            all.addAll(provided);
        }
        try {
            return of(all);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /**
     * Finds provider class names that more than one service file (from different URLs) lists. {@link ServiceLoader}
     * silently keeps only one of them, so the DTOs of the other jar would be missing.
     *
     * @return provider class name to the service file URLs naming it, only for names listed more than once
     */
    static Map<String, List<URL>> duplicateProviders(ClassLoader classLoader) {
        Map<String, List<URL>> byProvider = new LinkedHashMap<>();
        try {
            Enumeration<URL> resources = classLoader.getResources(SERVICE_FILE);
            while (resources.hasMoreElements()) {
                URL url = resources.nextElement();
                for (String provider : providerNames(url)) {
                    List<URL> urls = byProvider.computeIfAbsent(provider, k -> new ArrayList<>());
                    if (!urls.contains(url)) {
                        urls.add(url);
                    }
                }
            }
        } catch (IOException | UncheckedIOException e) {
            LOG.log(System.Logger.Level.DEBUG, "could not scan " + SERVICE_FILE + " resources", e);
            return Map.of();
        }
        byProvider.values().removeIf(urls -> urls.size() < 2);
        return byProvider;
    }

    private static List<String> providerNames(URL url) throws IOException {
        List<String> names = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(url.openStream(),
                StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                int comment = line.indexOf('#');
                String name = (comment >= 0 ? line.substring(0, comment) : line).trim();
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    /**
     * Builds a registry from explicit descriptors.
     *
     * @param descriptors the descriptors
     * @return the registry
     * @throws IllegalArgumentException if a DTO class appears more than once
     */
    public static SalesforceModelRegistry of(Collection<SObjectDescriptor> descriptors) {
        Objects.requireNonNull(descriptors, "descriptors");
        Map<Class<?>, SObjectDescriptor> byDtoType = new HashMap<>();
        for (SObjectDescriptor descriptor : descriptors) {
            Objects.requireNonNull(descriptor, "descriptors must not contain null");
            SObjectDescriptor previous = byDtoType.putIfAbsent(descriptor.dtoType(), descriptor);
            if (previous != null) {
                throw new IllegalArgumentException("duplicate Salesforce model for DTO "
                        + descriptor.dtoType().getName() + " (sObjects " + previous.sobjectName()
                        + " and " + descriptor.sobjectName() + ")");
            }
        }
        return new SalesforceModelRegistry(List.copyOf(descriptors), Map.copyOf(byDtoType));
    }

    /** @return every descriptor, in provider order (unmodifiable) */
    public List<SObjectDescriptor> sobjects() {
        return sobjects;
    }

    /**
     * @param dtoType a DTO class
     * @return its descriptor
     */
    public Optional<SObjectDescriptor> find(Class<?> dtoType) {
        Objects.requireNonNull(dtoType, "dtoType");
        return Optional.ofNullable(byDtoType.get(dtoType));
    }

    /**
     * @param sobjectName an sObject API name (case-insensitive, as in Salesforce)
     * @return the first descriptor for that sObject; see {@link #findAll(String)} when several DTOs project it
     */
    public Optional<SObjectDescriptor> find(String sobjectName) {
        Objects.requireNonNull(sobjectName, "sobjectName");
        return sobjects.stream().filter(d -> d.sobjectName().equalsIgnoreCase(sobjectName)).findFirst();
    }

    /**
     * @param sobjectName an sObject API name (case-insensitive)
     * @return every descriptor for that sObject, in provider order
     */
    public List<SObjectDescriptor> findAll(String sobjectName) {
        Objects.requireNonNull(sobjectName, "sobjectName");
        return sobjects.stream().filter(d -> d.sobjectName().equalsIgnoreCase(sobjectName)).toList();
    }

    @Override
    public String toString() {
        return "SalesforceModelRegistry" + sobjects.stream().map(d -> d.dtoType().getSimpleName()).toList();
    }
}

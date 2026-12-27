package com.powertakeoff.salesforce.client.json;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Locale;

import com.fasterxml.jackson.databind.PropertyName;
import com.fasterxml.jackson.databind.cfg.MapperConfig;
import com.fasterxml.jackson.databind.introspect.Annotated;
import com.fasterxml.jackson.databind.introspect.AnnotatedClass;
import com.fasterxml.jackson.databind.introspect.AnnotatedField;
import com.fasterxml.jackson.databind.introspect.AnnotatedMember;
import com.fasterxml.jackson.databind.introspect.AnnotatedMethod;
import com.fasterxml.jackson.databind.introspect.AnnotatedParameter;
import com.fasterxml.jackson.databind.introspect.JacksonAnnotationIntrospector;
import com.powertakeoff.salesforce.soql.annotation.SChildren;
import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;
import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

/**
 * Jackson introspector that maps {@code @SObject} DTOs by their SOQL annotations.
 *
 * <ul>
 *   <li>{@code @SField}, {@code @SParent} and {@code @SChildren} values become JSON property names, on record
 *       components, canonical-constructor parameters, fields, getters and setters. An unannotated getter or setter
 *       whose bean property matches an annotated field of the same class inherits that field's name, so POJOs are
 *       populated through their setters when present and through the field otherwise.</li>
 *   <li>Every other member of an {@code @SObject} class is ignored.</li>
 *   <li>{@code @SChildren} members unwrap the {@code {"records":[...]}} subquery wrapper; collection {@code @SField}
 *       members read multi-select picklists ({@code "A;B"}).</li>
 *   <li>Enum constants read and write their {@code @SValue}; an unmapped value deserializes to the constant named
 *       {@code UNKNOWN}. Enum {@code @SField} members use an exact-value lookup, so numeric strings are never read as
 *       ordinals.</li>
 * </ul>
 *
 * <p>Classes without {@code @SObject} keep the default Jackson behaviour.
 */
public class SoqlAnnotationIntrospector extends JacksonAnnotationIntrospector {

    private static final long serialVersionUID = 1L;

    /** Creates the introspector. */
    public SoqlAnnotationIntrospector() {
    }

    @Override
    public PropertyName findNameForDeserialization(Annotated a) {
        String name = soqlName(a);
        return name != null ? PropertyName.construct(name) : super.findNameForDeserialization(a);
    }

    @Override
    public PropertyName findNameForSerialization(Annotated a) {
        String name = soqlName(a);
        return name != null ? PropertyName.construct(name) : super.findNameForSerialization(a);
    }

    @Override
    public boolean hasIgnoreMarker(AnnotatedMember m) {
        boolean property = m instanceof AnnotatedField || m instanceof AnnotatedMethod
                || m instanceof AnnotatedParameter;
        if (property && isSObjectClass(m.getDeclaringClass()) && soqlName(m) == null) {
            return true;
        }
        return super.hasIgnoreMarker(m);
    }

    @Override
    public Object findDeserializer(Annotated a) {
        java.lang.annotation.Annotation annotation = soqlAnnotation(a);
        if (annotation instanceof SChildren) {
            return ChildRelationshipDeserializer.class;
        }
        if (annotation instanceof SField) {
            Class<?> valueType = rawValueType(a);
            if (valueType != null && Collection.class.isAssignableFrom(valueType)) {
                return MultiPicklistDeserializer.class;
            }
            if (valueType != null && valueType.isEnum()) {
                return PicklistDeserializer.class;
            }
        }
        return super.findDeserializer(a);
    }

    @Override
    public String[] findEnumValues(MapperConfig<?> config, AnnotatedClass annotatedClass, Enum<?>[] enumValues,
                                   String[] names) {
        String[] result = super.findEnumValues(config, annotatedClass, enumValues, names);
        for (int i = 0; i < enumValues.length; i++) {
            String value = SoqlLiterals.enumValue(enumValues[i]);
            if (!value.equals(enumValues[i].name())) {
                result[i] = value;
            }
        }
        return result;
    }

    @Override
    public Enum<?> findDefaultEnumValue(AnnotatedClass annotatedClass, Enum<?>[] enumValues) {
        Enum<?> explicit = super.findDefaultEnumValue(annotatedClass, enumValues);
        if (explicit != null) {
            return explicit;
        }
        for (Enum<?> value : enumValues) {
            if (value.name().equals(PicklistEnums.UNKNOWN)) {
                return value;
            }
        }
        return null;
    }

    private static boolean isSObjectClass(Class<?> type) {
        return type != null && type.isAnnotationPresent(SObject.class);
    }

    private static String soqlName(Annotated a) {
        java.lang.annotation.Annotation annotation = soqlAnnotation(a);
        if (annotation instanceof SField f) {
            return f.value();
        }
        if (annotation instanceof SParent p) {
            return p.value();
        }
        if (annotation instanceof SChildren c) {
            return c.value();
        }
        return null;
    }

    /** The SOQL mapping annotation on {@code a}, or on the field a getter/setter {@code a} belongs to. */
    private static java.lang.annotation.Annotation soqlAnnotation(Annotated a) {
        java.lang.annotation.Annotation direct = directAnnotation(a);
        if (direct != null) {
            return direct;
        }
        if (a instanceof AnnotatedMethod method && isSObjectClass(method.getDeclaringClass())) {
            Field field = linkedField(method);
            if (field != null) {
                if (field.isAnnotationPresent(SField.class)) {
                    return field.getAnnotation(SField.class);
                }
                if (field.isAnnotationPresent(SParent.class)) {
                    return field.getAnnotation(SParent.class);
                }
                return field.getAnnotation(SChildren.class);
            }
        }
        return null;
    }

    private static java.lang.annotation.Annotation directAnnotation(Annotated a) {
        SField field = a.getAnnotation(SField.class);
        if (field != null) {
            return field;
        }
        SParent parent = a.getAnnotation(SParent.class);
        if (parent != null) {
            return parent;
        }
        return a.getAnnotation(SChildren.class);
    }

    /** The annotated field of the declaring class that a bean getter/setter refers to, or {@code null}. */
    private static Field linkedField(AnnotatedMethod method) {
        String name = method.getName();
        String property;
        if (method.getParameterCount() == 1 && name.length() > 3 && name.startsWith("set")) {
            property = name.substring(3);
        } else if (method.getParameterCount() == 0 && name.length() > 3 && name.startsWith("get")) {
            property = name.substring(3);
        } else if (method.getParameterCount() == 0 && name.length() > 2 && name.startsWith("is")) {
            property = name.substring(2);
        } else {
            return null;
        }
        String decapitalized = property.substring(0, 1).toLowerCase(Locale.ROOT) + property.substring(1);
        for (String candidate : new String[] {decapitalized, property}) {
            try {
                Field field = method.getDeclaringClass().getDeclaredField(candidate);
                if (field.isAnnotationPresent(SField.class) || field.isAnnotationPresent(SParent.class)
                        || field.isAnnotationPresent(SChildren.class)) {
                    return field;
                }
            } catch (NoSuchFieldException e) {
                // try the next spelling
            }
        }
        return null;
    }

    private static Class<?> rawValueType(Annotated a) {
        if (a instanceof AnnotatedField || a instanceof AnnotatedParameter) {
            return a.getRawType();
        }
        if (a instanceof AnnotatedMethod method) {
            if (method.getParameterCount() == 1) {
                return method.getRawParameterType(0);
            }
            return method.getRawReturnType();
        }
        return null;
    }
}

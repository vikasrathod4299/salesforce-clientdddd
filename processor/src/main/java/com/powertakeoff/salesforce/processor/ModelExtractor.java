package com.powertakeoff.salesforce.processor;

import com.powertakeoff.salesforce.processor.SObjectModel.Relationship;
import com.powertakeoff.salesforce.processor.SObjectModel.ScalarField;
import com.powertakeoff.salesforce.soql.annotation.SChildren;
import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;
import com.powertakeoff.salesforce.soql.annotation.SValue;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.TypeName;

import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.tools.Diagnostic;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Validates an {@code @SObject} type and turns it into an {@link SObjectModel}, reporting every
 * problem as a compile-time error on the offending element.
 */
final class ModelExtractor {

    static final String SUPPORTED_TYPES = "String, Boolean, Integer, Long, Double, BigDecimal (and the primitives"
            + " boolean, int, long, double), LocalDate, OffsetDateTime, Instant, an enum, and Set/List of an enum";

    private static final Pattern API_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    /** No-argument methods every generated metamodel already has (from SObjectPath and Object). */
    private static final Set<String> RESERVED_METHOD_NAMES = Set.of("path", "sobjectName", "dtoType", "fields",
            "toString", "hashCode", "getClass", "notify", "notifyAll", "wait", "clone", "finalize");

    /**
     * Field names that would hide the first segment of the fully qualified names the generated metamodel uses in
     * expressions ({@code com.powertakeoff...Path.root(..)}, {@code java.util.List.of(..)}).
     */
    private static final Set<String> RESERVED_FIELD_NAMES = Set.of("com", "java");

    private final Elements elements;
    private final Messager messager;

    ModelExtractor(ProcessingEnvironment env) {
        this.elements = env.getElementUtils();
        this.messager = env.getMessager();
    }

    /**
     * @param type an {@code @SObject} type
     * @return whether a member type (or the superclass) of {@code type} could not be resolved yet, e.g.
     *         because another processor generates it in a later round
     */
    boolean hasUnresolvedTypes(TypeElement type) {
        if (type.getKind() == ElementKind.CLASS && containsError(type.getSuperclass())) {
            return true;
        }
        for (Element member : members(type)) {
            if (containsError(member.asType())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Validates {@code type} and builds its model.
     *
     * @param type             an {@code @SObject} type
     * @param knownSourceTypes canonical names of every {@code @SObject} type of this compilation; their
     *                         metamodels are generated now and need not exist yet
     * @return the model, or empty if errors were reported
     */
    Optional<SObjectModel> extract(TypeElement type, Predicate<String> knownSourceTypes) {
        Errors errors = new Errors();
        if (type.getKind() != ElementKind.CLASS && type.getKind() != ElementKind.RECORD) {
            errors.report(type, "@SObject is only supported on classes and records");
            return Optional.empty();
        }
        if (type.getNestingKind() != NestingKind.TOP_LEVEL) {
            errors.report(type, "@SObject type must be a top-level type; nested and inner (non-static) classes"
                    + " are not supported");
        }
        if (!type.getTypeParameters().isEmpty()) {
            errors.report(type, "@SObject type must not be generic");
        }
        String sobjectName = type.getAnnotation(SObject.class).value();
        if (!API_NAME.matcher(sobjectName).matches()) {
            errors.report(type, "invalid sObject API name '" + sobjectName + "': must match " + API_NAME);
        }
        if (errors.any) {
            return Optional.empty();
        }

        ClassName dto = ClassName.get(type);
        String pkg = dto.packageName();
        ClassName metamodel = SObjectModel.metamodelOf(dto);
        List<ScalarField> fields = new ArrayList<>();
        List<Relationship> parents = new ArrayList<>();
        List<Relationship> children = new ArrayList<>();
        Set<String> referenced = new LinkedHashSet<>();
        referenced.add(dto.canonicalName());
        Map<String, String> apiNames = new HashMap<>();
        Map<String, String> relationshipNames = new HashMap<>();
        Set<String> javaNames = new LinkedHashSet<>();

        for (Element member : members(type)) {
            SField field = member.getAnnotation(SField.class);
            SParent parent = member.getAnnotation(SParent.class);
            SChildren child = member.getAnnotation(SChildren.class);
            int count = (field != null ? 1 : 0) + (parent != null ? 1 : 0) + (child != null ? 1 : 0);
            if (count == 0) {
                continue;
            }
            if (count > 1) {
                errors.report(member, "only one of @SField, @SParent and @SChildren may be used on a member");
                continue;
            }
            if (member.getModifiers().contains(Modifier.STATIC)) {
                errors.report(member, "@SField, @SParent and @SChildren must not be used on static fields");
                continue;
            }
            String javaName = member.getSimpleName().toString();
            if (!javaNames.add(javaName)) {
                errors.report(member, "member name '" + javaName + "' is mapped more than once in the type hierarchy"
                        + " of " + dto.canonicalName());
                continue;
            }
            if (field != null) {
                scalar(member, field.value(), metamodel, apiNames, errors).ifPresent(f -> {
                    fields.add(f);
                    if (f.enumType() != null) {
                        referenced.add(f.enumType().canonicalName());
                    }
                });
            } else {
                boolean isParent = parent != null;
                String name = isParent ? parent.value() : child.value();
                relationship(member, name, isParent, metamodel, relationshipNames, knownSourceTypes, errors)
                        .ifPresent(r -> {
                            (isParent ? parents : children).add(r);
                            referenced.add(r.targetDto().canonicalName());
                        });
            }
        }
        if (errors.any) {
            return Optional.empty();
        }
        Set<String> memberNames = new LinkedHashSet<>(javaNames);
        String rootFieldName = rootFieldName(dto.simpleName(), memberNames);
        return Optional.of(new SObjectModel(dto, sobjectName, rootFieldName, fields, parents, children, referenced));
    }

    private Optional<ScalarField> scalar(Element member, String apiName, ClassName metamodel,
                                         Map<String, String> apiNames, Errors errors) {
        String javaName = member.getSimpleName().toString();
        if (!API_NAME.matcher(apiName).matches()) {
            errors.report(member, "invalid field API name '" + apiName + "': must match " + API_NAME);
            return Optional.empty();
        }
        if (RESERVED_FIELD_NAMES.contains(javaName)) {
            errors.report(member, "field member name '" + javaName + "' would hide a package name used by the"
                    + " generated metamodel; rename the member");
            return Optional.empty();
        }
        String previous = apiNames.putIfAbsent(apiName.toLowerCase(Locale.ROOT), javaName);
        if (previous != null) {
            errors.report(member, "duplicate @SField API name '" + apiName + "' (already used by member '"
                    + previous + "')");
            return Optional.empty();
        }
        TypeMirror type = member.asType();
        switch (type.getKind()) {
            case BOOLEAN:
                return Optional.of(new ScalarField(javaName, apiName, FieldKind.BOOLEAN, TypeName.BOOLEAN,
                        TypeName.BOOLEAN.box(), null));
            case INT:
            case LONG:
            case DOUBLE: {
                TypeName primitive = TypeName.get(type);
                return Optional.of(new ScalarField(javaName, apiName, FieldKind.NUMBER, primitive, primitive.box(),
                        null));
            }
            case DECLARED:
                break;
            default:
                errors.report(member, unsupported(type));
                return Optional.empty();
        }
        DeclaredType declared = (DeclaredType) type;
        TypeElement element = (TypeElement) declared.asElement();
        if (element.getKind() == ElementKind.ENUM) {
            if (!validPicklistEnum(member, element, metamodel, errors)) {
                return Optional.empty();
            }
            ClassName enumType = ClassName.get(element);
            return Optional.of(new ScalarField(javaName, apiName, FieldKind.PICKLIST, enumType, enumType, enumType));
        }
        String qualified = element.getQualifiedName().toString();
        FieldKind kind = switch (qualified) {
            case "java.lang.String" -> isIdName(apiName) ? FieldKind.ID : FieldKind.STRING;
            case "java.lang.Boolean" -> FieldKind.BOOLEAN;
            case "java.lang.Integer", "java.lang.Long", "java.lang.Double", "java.math.BigDecimal" -> FieldKind.NUMBER;
            case "java.time.LocalDate" -> FieldKind.DATE;
            case "java.time.OffsetDateTime", "java.time.Instant" -> FieldKind.DATETIME;
            case "java.util.Set", "java.util.List" -> FieldKind.MULTIPICKLIST;
            default -> null;
        };
        if (kind == null) {
            errors.report(member, unsupported(type));
            return Optional.empty();
        }
        ClassName raw = ClassName.get(element);
        if (kind != FieldKind.MULTIPICKLIST) {
            return Optional.of(new ScalarField(javaName, apiName, kind, raw, raw, null));
        }
        List<? extends TypeMirror> args = declared.getTypeArguments();
        if (args.size() != 1 || args.get(0).getKind() != TypeKind.DECLARED
                || ((DeclaredType) args.get(0)).asElement().getKind() != ElementKind.ENUM) {
            errors.report(member, unsupported(type));
            return Optional.empty();
        }
        TypeElement enumElement = (TypeElement) ((DeclaredType) args.get(0)).asElement();
        if (!validPicklistEnum(member, enumElement, metamodel, errors)) {
            return Optional.empty();
        }
        ClassName enumType = ClassName.get(enumElement);
        return Optional.of(new ScalarField(javaName, apiName, kind, raw, raw, enumType));
    }

    private Optional<Relationship> relationship(Element member, String name, boolean isParent, ClassName metamodel,
                                                Map<String, String> relationshipNames,
                                                Predicate<String> knownSourceTypes, Errors errors) {
        String annotation = isParent ? "@SParent" : "@SChildren";
        String javaName = member.getSimpleName().toString();
        if (!API_NAME.matcher(name).matches()) {
            errors.report(member, "invalid relationship name '" + name + "': must match " + API_NAME);
            return Optional.empty();
        }
        if (RESERVED_METHOD_NAMES.contains(javaName)) {
            errors.report(member, "relationship member name '" + javaName + "' clashes with a method inherited by"
                    + " the generated metamodel; rename the member");
            return Optional.empty();
        }
        String previous = relationshipNames.putIfAbsent(name.toLowerCase(Locale.ROOT), javaName);
        if (previous != null) {
            errors.report(member, "duplicate relationship name '" + name + "' (already used by member '"
                    + previous + "')");
            return Optional.empty();
        }
        TypeMirror type = member.asType();
        TypeMirror target;
        if (isParent) {
            target = type;
        } else {
            target = listElementType(type);
            if (target == null) {
                errors.report(member, "@SChildren must be declared as List<T> where T is an @SObject type");
                return Optional.empty();
            }
        }
        TypeElement targetElement = target.getKind() == TypeKind.DECLARED
                ? (TypeElement) ((DeclaredType) target).asElement() : null;
        SObject targetSObject = targetElement != null ? targetElement.getAnnotation(SObject.class) : null;
        if (targetSObject == null) {
            errors.report(member, annotation + " target " + target + " is not an @SObject type");
            return Optional.empty();
        }
        ClassName targetDto = ClassName.get(targetElement);
        if (isParent) {
            String targetName = targetDto.canonicalName();
            ClassName targetMetamodel = SObjectModel.metamodelOf(targetDto);
            boolean available = targetElement.getNestingKind() == NestingKind.TOP_LEVEL
                    && (knownSourceTypes.test(targetName)
                    || elements.getTypeElement(targetMetamodel.canonicalName()) != null);
            if (!available) {
                errors.report(member, "metamodel " + targetMetamodel.canonicalName() + " for @SParent target "
                        + targetName + " was not found; compile " + targetName
                        + " with the SOQL metamodel processor");
                return Optional.empty();
            }
        } else if (!Accessibility.isAccessible(targetElement, metamodel.packageName(), elements)) {
            errors.report(member, notAccessible(targetElement, metamodel));
            return Optional.empty();
        }
        return Optional.of(new Relationship(javaName, name, targetDto, targetSObject.value()));
    }

    private boolean validPicklistEnum(Element member, TypeElement enumElement, ClassName metamodel, Errors errors) {
        List<Element> constants = enumElement.getEnclosedElements().stream()
                .filter(e -> e.getKind() == ElementKind.ENUM_CONSTANT)
                .map(Element.class::cast)
                .toList();
        boolean ok = true;
        if (constants.stream().noneMatch(c -> c.getSimpleName().contentEquals("UNKNOWN"))) {
            errors.report(member, "picklist enum " + enumElement.getQualifiedName()
                    + " must declare an UNKNOWN constant (the fallback for picklist values added later)");
            ok = false;
        }
        Map<String, String> values = new HashMap<>();
        for (Element constant : constants) {
            SValue sValue = constant.getAnnotation(SValue.class);
            String value = sValue != null ? sValue.value() : constant.getSimpleName().toString();
            String other = values.putIfAbsent(value, constant.getSimpleName().toString());
            if (other != null) {
                errors.report(member, "picklist enum " + enumElement.getQualifiedName() + " maps both " + other
                        + " and " + constant.getSimpleName() + " to the value '" + value + "'");
                ok = false;
            }
        }
        if (!Accessibility.isAccessible(enumElement, metamodel.packageName(), elements)) {
            errors.report(member, notAccessible(enumElement, metamodel));
            ok = false;
        }
        return ok;
    }

    private static TypeMirror listElementType(TypeMirror type) {
        if (type.getKind() != TypeKind.DECLARED) {
            return null;
        }
        DeclaredType declared = (DeclaredType) type;
        TypeElement element = (TypeElement) declared.asElement();
        if (!element.getQualifiedName().contentEquals("java.util.List") || declared.getTypeArguments().size() != 1) {
            return null;
        }
        TypeMirror arg = declared.getTypeArguments().get(0);
        return arg.getKind() == TypeKind.DECLARED ? arg : null;
    }

    /**
     * The members that may carry mapping annotations: record components for records; for classes, the
     * fields of the class and its superclasses, superclass fields first.
     */
    private static List<Element> members(TypeElement type) {
        if (type.getKind() == ElementKind.RECORD) {
            return List.copyOf(type.getRecordComponents());
        }
        Deque<TypeElement> hierarchy = new ArrayDeque<>();
        for (TypeElement t = type; t != null; t = superclassOf(t)) {
            if (t.getQualifiedName().contentEquals("java.lang.Object")) {
                break;
            }
            hierarchy.push(t);
        }
        List<Element> members = new ArrayList<>();
        for (TypeElement t : hierarchy) {
            members.addAll(ElementFilter.fieldsIn(t.getEnclosedElements()));
        }
        return members;
    }

    private static TypeElement superclassOf(TypeElement type) {
        TypeMirror superclass = type.getSuperclass();
        return superclass.getKind() == TypeKind.DECLARED ? (TypeElement) ((DeclaredType) superclass).asElement() : null;
    }

    private static boolean containsError(TypeMirror type) {
        if (type.getKind() == TypeKind.ERROR) {
            return true;
        }
        if (type.getKind() == TypeKind.DECLARED) {
            for (TypeMirror arg : ((DeclaredType) type).getTypeArguments()) {
                if (containsError(arg)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Implements the {@code FieldKind.ID} rule: the API name is {@code Id} or ends with {@code Id}, and it
     * is not a custom ({@code __c}) field.
     */
    static boolean isIdName(String apiName) {
        return apiName.endsWith("Id") && !apiName.endsWith("__c");
    }

    /**
     * The lowerCamel form of the DTO simple name ({@code Account} -> {@code account}, {@code URLRecord} ->
     * {@code urlRecord}), with {@code Root} appended while it collides with a member name or a keyword.
     */
    static String rootFieldName(String simpleName, Set<String> memberNames) {
        String name = lowerCamel(simpleName);
        while (memberNames.contains(name) || !SourceVersion.isName(name)) {
            name += "Root";
        }
        return name;
    }

    static String lowerCamel(String name) {
        int upper = 0;
        while (upper < name.length() && Character.isUpperCase(name.charAt(upper))) {
            upper++;
        }
        if (upper == 0) {
            return name;
        }
        boolean wordFollows = upper > 1 && upper < name.length() && Character.isLowerCase(name.charAt(upper));
        int cut = wordFollows ? upper - 1 : upper;
        return name.substring(0, cut).toLowerCase(Locale.ROOT) + name.substring(cut);
    }

    private static String unsupported(TypeMirror type) {
        return "unsupported type " + type + " for @SField; supported types are " + SUPPORTED_TYPES;
    }

    static String notAccessible(TypeElement type, ClassName generated) {
        return "type " + type.getQualifiedName() + " is not accessible from generated class "
                + generated.canonicalName() + "; make it public";
    }

    /** Reports errors and remembers whether any was reported. */
    private final class Errors {
        private boolean any;

        void report(Element element, String message) {
            any = true;
            messager.printMessage(Diagnostic.Kind.ERROR, Objects.requireNonNull(message), element);
        }
    }
}

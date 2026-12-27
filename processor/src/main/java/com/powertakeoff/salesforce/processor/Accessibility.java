package com.powertakeoff.salesforce.processor;

import javax.lang.model.element.Element;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import java.util.Set;

/** Checks whether generated code in a given package may refer to a type. */
final class Accessibility {

    private Accessibility() {
    }

    /**
     * @param type        the referenced type
     * @param fromPackage the package of the generated class referring to it
     * @param elements    element utilities
     * @return whether {@code type} and every type enclosing it are visible from {@code fromPackage}
     */
    static boolean isAccessible(TypeElement type, String fromPackage, Elements elements) {
        for (Element e = type; e instanceof TypeElement; e = e.getEnclosingElement()) {
            Set<Modifier> modifiers = e.getModifiers();
            if (modifiers.contains(Modifier.PRIVATE)) {
                return false;
            }
            if (!modifiers.contains(Modifier.PUBLIC)
                    && !elements.getPackageOf(e).getQualifiedName().contentEquals(fromPackage)) {
                return false;
            }
        }
        return true;
    }
}

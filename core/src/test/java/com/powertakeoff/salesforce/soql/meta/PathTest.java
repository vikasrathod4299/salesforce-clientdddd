package com.powertakeoff.salesforce.soql.meta;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class PathTest {

    @Test
    void rootPath() {
        Path root = Path.root("Account");
        assertThat(root.depth()).isZero();
        assertThat(root.isRoot()).isTrue();
        assertThat(root.rootSObject()).isEqualTo("Account");
        assertThat(root.qualify("Name")).isEqualTo("Name");
        assertThat(root.relationships()).isEmpty();
    }

    @Test
    void parentPathsQualifyFieldNames() {
        Path owner = Path.root("Contact").parent("Account").parent("Owner");
        assertThat(owner.depth()).isEqualTo(2);
        assertThat(owner.isRoot()).isFalse();
        assertThat(owner.rootSObject()).isEqualTo("Contact");
        assertThat(owner.qualify("Name")).isEqualTo("Account.Owner.Name");
        assertThat(owner.relationships()).containsExactly("Account", "Owner");
    }

    @Test
    void parentReturnsNewInstance() {
        Path root = Path.root("Account");
        Path owner = root.parent("Owner");
        assertThat(root.isRoot()).isTrue();
        assertThat(owner).isNotSameAs(root);
    }

    @Test
    void constructionNeverFailsOnDepth() {
        Path p = Path.root("Account");
        for (int i = 0; i < 10; i++) {
            p = p.parent("Parent");
        }
        assertThat(p.depth()).isEqualTo(10);
    }

    @Test
    void equalityAndToString() {
        assertThat(Path.root("Account").parent("Owner")).isEqualTo(Path.root("Account").parent("Owner"))
                .hasSameHashCodeAs(Path.root("Account").parent("Owner"))
                .isNotEqualTo(Path.root("Account").parent("Parent"))
                .isNotEqualTo(Path.root("Contact").parent("Owner"));
        assertThat(Path.root("Account").parent("Owner").parent("Manager")).hasToString("Account:Owner.Manager");
        assertThat(Path.root("Account")).hasToString("Account");
    }

    @Test
    void invalidNamesAreRejected() {
        assertThatNullPointerException().isThrownBy(() -> Path.root(null));
        assertThatIllegalArgumentException().isThrownBy(() -> Path.root("Account WHERE"));
        assertThatIllegalArgumentException().isThrownBy(() -> Path.root("Account").parent("Owner.Manager"));
        assertThatIllegalArgumentException().isThrownBy(() -> Path.root("Account").qualify("Name)"));
        assertThatNullPointerException().isThrownBy(() -> Path.root("Account").parent(null));
    }
}

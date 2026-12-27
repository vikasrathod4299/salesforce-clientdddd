package com.powertakeoff.salesforce.soql.model;

import com.powertakeoff.salesforce.soql.testmodel.Industry;
import com.powertakeoff.salesforce.soql.testmodel.Region;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity;
import com.powertakeoff.salesforce.soql.testmodel.TestUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SalesforceModelRegistryTest {

    @TempDir
    Path tempDir;

    private URLClassLoader loaderWithProviders(Class<?>... providers) throws IOException {
        Path services = tempDir.resolve("META-INF/services");
        Files.createDirectories(services);
        List<String> lines = new ArrayList<>();
        for (Class<?> provider : providers) {
            lines.add(provider.getName());
        }
        Files.write(services.resolve(SalesforceModel.class.getName()), lines);
        return new URLClassLoader(new URL[] {tempDir.toUri().toURL()}, getClass().getClassLoader());
    }

    @Test
    void ofIndexesByDtoTypeAndName() {
        SalesforceModelRegistry registry = SalesforceModelRegistry.of(List.of(TestModels.ACCOUNT, TestModels.USER));
        assertThat(registry.sobjects()).containsExactly(TestModels.ACCOUNT, TestModels.USER);
        assertThat(registry.find(TestAccount.class)).contains(TestModels.ACCOUNT);
        assertThat(registry.find(TestOpportunity.class)).isEmpty();
        assertThat(registry.find("Account")).contains(TestModels.ACCOUNT);
        assertThat(registry.find("account")).contains(TestModels.ACCOUNT);
        assertThat(registry.find("Contact")).isEmpty();
        assertThat(registry.toString()).contains("TestAccount", "TestUser");
    }

    @Test
    void emptyRegistry() {
        SalesforceModelRegistry registry = SalesforceModelRegistry.of(List.of());
        assertThat(registry.sobjects()).isEmpty();
        assertThat(registry.find(TestAccount.class)).isEmpty();
    }

    @Test
    void sameSObjectOnDifferentDtosIsAllowed() {
        SalesforceModelRegistry registry =
                SalesforceModelRegistry.of(List.of(TestModels.ACCOUNT, TestModels.ACCOUNT_PROJECTION));
        assertThat(registry.find("Account")).contains(TestModels.ACCOUNT);
        assertThat(registry.findAll("Account")).containsExactly(TestModels.ACCOUNT, TestModels.ACCOUNT_PROJECTION);
        assertThat(registry.find(Object.class)).contains(TestModels.ACCOUNT_PROJECTION);
    }

    @Test
    void duplicateDtoTypeIsRejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SalesforceModelRegistry.of(List.of(TestModels.ACCOUNT, TestModels.ACCOUNT)))
                .withMessageContaining(TestAccount.class.getName());
    }

    @Test
    void registryIsImmutable() {
        List<SObjectDescriptor> source = new ArrayList<>(List.of(TestModels.ACCOUNT));
        SalesforceModelRegistry registry = SalesforceModelRegistry.of(source);
        source.add(TestModels.USER);
        assertThat(registry.sobjects()).containsExactly(TestModels.ACCOUNT);
        assertThatThrownBy(() -> registry.sobjects().add(TestModels.USER))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void loadDiscoversAllProviders() throws IOException {
        try (URLClassLoader cl = loaderWithProviders(TestModels.AccountModel.class, TestModels.OpportunityModel.class)) {
            SalesforceModelRegistry registry = SalesforceModelRegistry.load(cl);
            assertThat(registry.sobjects()).containsExactly(TestModels.ACCOUNT, TestModels.USER,
                    TestModels.OPPORTUNITY, TestModels.ACCOUNT_PROJECTION);
            assertThat(registry.find(TestUser.class)).contains(TestModels.USER);
            assertThat(registry.find("Opportunity")).contains(TestModels.OPPORTUNITY);
        }
    }

    @Test
    void loadUsesThreadContextClassLoader() throws IOException {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try (URLClassLoader cl = loaderWithProviders(TestModels.OpportunityModel.class)) {
            thread.setContextClassLoader(cl);
            assertThat(SalesforceModelRegistry.load().find(TestOpportunity.class)).contains(TestModels.OPPORTUNITY);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    @Test
    void loadWithNoProvidersIsEmpty() {
        assertThat(SalesforceModelRegistry.load(getClass().getClassLoader()).sobjects()).isEmpty();
    }

    @Test
    void providerNameListedByTwoServiceFilesIsDetected() throws IOException {
        Path first = Files.createDirectories(tempDir.resolve("one/META-INF/services"));
        Path second = Files.createDirectories(tempDir.resolve("two/META-INF/services"));
        String file = SalesforceModel.class.getName();
        Files.writeString(first.resolve(file), "# generated\n" + TestModels.AccountModel.class.getName() + "\n");
        Files.writeString(second.resolve(file), TestModels.AccountModel.class.getName() + "  # same name\n"
                + TestModels.OpportunityModel.class.getName() + "\n");
        try (URLClassLoader cl = new URLClassLoader(new URL[] {tempDir.resolve("one").toUri().toURL(),
                tempDir.resolve("two").toUri().toURL()}, getClass().getClassLoader())) {
            assertThat(SalesforceModelRegistry.duplicateProviders(cl))
                    .containsOnlyKeys(TestModels.AccountModel.class.getName())
                    .hasEntrySatisfying(TestModels.AccountModel.class.getName(), urls -> assertThat(urls).hasSize(2));
            // loading still works (and logs a warning); ServiceLoader keeps one AccountModel
            assertThat(SalesforceModelRegistry.load(cl).find(TestOpportunity.class)).isPresent();
        }
        try (URLClassLoader cl = loaderWithProviders(TestModels.AccountModel.class)) {
            assertThat(SalesforceModelRegistry.duplicateProviders(cl)).isEmpty();
        }
    }

    @Test
    void duplicateDtoAcrossProvidersFailsLoad() throws IOException {
        try (URLClassLoader cl = loaderWithProviders(TestModels.AccountModel.class,
                TestModels.DuplicateAccountModel.class)) {
            assertThatIllegalStateException().isThrownBy(() -> SalesforceModelRegistry.load(cl))
                    .withMessageContaining("duplicate").withMessageContaining(TestAccount.class.getName());
        }
    }

    @Test
    void nullArguments() {
        SalesforceModelRegistry registry = SalesforceModelRegistry.of(List.of(TestModels.ACCOUNT));
        assertThatNullPointerException().isThrownBy(() -> SalesforceModelRegistry.load(null));
        assertThatNullPointerException().isThrownBy(() -> SalesforceModelRegistry.of(null));
        List<SObjectDescriptor> withNull = new ArrayList<>();
        withNull.add(null);
        assertThatNullPointerException().isThrownBy(() -> SalesforceModelRegistry.of(withNull));
        assertThatNullPointerException().isThrownBy(() -> registry.find((Class<?>) null));
        assertThatNullPointerException().isThrownBy(() -> registry.find((String) null));
        assertThatNullPointerException().isThrownBy(() -> registry.findAll(null));
    }

    @Test
    void sobjectDescriptorCopiesListsAndFindsFields() {
        List<FieldDescriptor> fields = new ArrayList<>(TestModels.ACCOUNT.fields());
        SObjectDescriptor d = new SObjectDescriptor("Account", TestAccount.class, fields, List.of(), List.of());
        fields.clear();
        assertThat(d.fields()).hasSize(4);
        assertThat(d.field("industry")).map(FieldDescriptor::kind).contains(FieldKind.PICKLIST);
        assertThat(d.field("Missing")).isEmpty();
        assertThatThrownBy(() -> d.fields().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatNullPointerException()
                .isThrownBy(() -> new SObjectDescriptor(null, TestAccount.class, List.of(), List.of(), List.of()));
        assertThatNullPointerException()
                .isThrownBy(() -> new SObjectDescriptor("A", TestAccount.class, null, List.of(), List.of()));
        assertThatNullPointerException()
                .isThrownBy(() -> new SObjectDescriptor("A", null, List.of(), List.of(), List.of()));
    }

    @Test
    void fieldDescriptorValidatesElementType() {
        assertThat(new FieldDescriptor("regions", "Regions__c", Set.class, Region.class, FieldKind.MULTIPICKLIST)
                .elementType()).isEqualTo(Region.class);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FieldDescriptor("industry", "Industry", Industry.class, null, FieldKind.PICKLIST));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FieldDescriptor("x", "X", Set.class, String.class, FieldKind.MULTIPICKLIST));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FieldDescriptor("name", "Name", String.class, String.class, FieldKind.STRING));
        assertThatNullPointerException()
                .isThrownBy(() -> new FieldDescriptor(null, "Name", String.class, null, FieldKind.STRING));
        assertThatNullPointerException()
                .isThrownBy(() -> new FieldDescriptor("name", "Name", String.class, null, null));
    }

    @Test
    void relationshipDescriptorValidates() {
        assertThat(new RelationshipDescriptor("owner", "Owner", TestUser.class, "User").targetSObjectName())
                .isEqualTo("User");
        assertThatNullPointerException()
                .isThrownBy(() -> new RelationshipDescriptor("owner", null, TestUser.class, "User"));
        assertThatNullPointerException()
                .isThrownBy(() -> new RelationshipDescriptor("owner", "Owner", null, "User"));
    }
}

package io.github.projectlinden;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaPackage;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import io.github.projectlinden.core.circle.CircleService;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;

import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rules as code: the module boundaries (ENGINEERING.md § 5, § 11). Reads the compiled main classes of all modules –
 * no Spring, no database, so it runs in a second.
 */
class ArchitectureTest {

    private static final String INVITATIONS = "io.github.projectlinden.core.invitation..";

    /**
     * Our main code only – test classes may break the rules (e.g. a test-only controller).
     */
    private static final JavaClasses LINDEN_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("io.github.projectlinden");

    @Test
    @DisplayName("control: the import sees classes from core and api – otherwise every rule would pass on nothing")
    void import_seesTheModules() {
        assertThat(LINDEN_CLASSES.contain("io.github.projectlinden.core.circle.CircleService")).as("core").isTrue();
        assertThat(LINDEN_CLASSES.contain("io.github.projectlinden.api.circle.CircleController")).as("api").isTrue();
        assertThat(LINDEN_CLASSES.contain("io.github.projectlinden.keycloak.KeycloakAccountProvisioning"))
                .as("the Keycloak adapter").isTrue();
    }

    @Test
    @DisplayName("only the Keycloak adapter knows Keycloak – everything else reaches it through AccountProvisioning")
    void keycloakAdapter_isReachedOnlyThroughThePort() {
        ArchRule rule = noClasses().that().resideOutsideOfPackage("io.github.projectlinden.keycloak..")
                .should().dependOnClassesThat().resideInAPackage("io.github.projectlinden.keycloak..")
                .because("the identity provider is a detail – core and the API stay the same if it changes, and the "
                        + "Admin API's power sits in one small package (SEC-002)");
        rule.check(LINDEN_CLASSES);
    }

    private static final String CORE = "io.github.projectlinden.core..";
    private static final String API = "io.github.projectlinden.api..";

    @Test
    @DisplayName("core knows nothing about HTTP or login tokens – no web, servlet or Spring Security classes")
    void core_knowsNothingAboutHttp() {
        ArchRule rule = noClasses().that().resideInAPackage(CORE)
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework.web..",
                        "org.springframework.http..",
                        "org.springframework.security..",
                        "jakarta.servlet..")
                .because("the rules must work the same whoever calls them – HTTP and tokens live in linden-api, "
                        + "core gets the user only as a UUID (ENGINEERING.md § 5)");
        rule.check(LINDEN_CLASSES);
    }

    @Test
    @DisplayName("the API holds no rules and no database details – no repositories, JPA, Spring Data, Hibernate or JDBC")
    void api_usesServicesNotTheDatabase() {
        ArchRule rule = noClasses().that().resideInAPackage(API)
                .should().dependOnClassesThat().areAssignableTo(Repository.class)
                .orShould().dependOnClassesThat().resideInAnyPackage(
                        "jakarta.persistence..",
                        "org.springframework.data..",
                        "org.hibernate..",
                        "org.springframework.jdbc..",
                        "javax.sql..",
                        "java.sql..")
                .because("every rule (membership, ownership, limits) lives in a core service – a controller that reads "
                        + "the database itself, through JPA or plain JDBC, skips them (ENGINEERING.md § 5)");
        rule.check(LINDEN_CLASSES);
    }

    @Test
    @DisplayName("the API opens no transactions – transactions belong to the core services")
    void api_opensNoTransactions() {
        ArchRule classes = noClasses().that().resideInAPackage(API)
                .should().beAnnotatedWith(org.springframework.transaction.annotation.Transactional.class)
                .orShould().beAnnotatedWith(jakarta.transaction.Transactional.class);
        ArchRule methods = noMethods().that().areDeclaredInClassesThat().resideInAPackage(API)
                .should().beAnnotatedWith(org.springframework.transaction.annotation.Transactional.class)
                .orShould().beAnnotatedWith(jakarta.transaction.Transactional.class)
                .because("transactions belong to the core services – Spring honours both annotations");
        classes.check(LINDEN_CLASSES);
        methods.check(LINDEN_CLASSES);
    }

    @Test
    @DisplayName("only invitations add members – no other class may call CircleService.addMember")
    void onlyInvitations_addMembers() {
        ArchRule rule = noClasses().that().resideOutsideOfPackage(INVITATIONS)
                .should().callMethod(CircleService.class, "addMember", UUID.class, UUID.class, byte[].class)
                .because("who may join a circle is decided by the invitation rules – owner check, one-time link, "
                        + "expiry (SEC-002, ADR-0010); a call from anywhere else would skip them all");
        rule.check(LINDEN_CLASSES);
    }

    @Test
    @DisplayName("control: InvitationService really calls addMember – otherwise the rule above would guard a name that no longer exists")
    void control_invitationServiceCallsAddMember() {
        ArchRule rule = classes().that().haveFullyQualifiedName("io.github.projectlinden.core.invitation.InvitationService")
                .should().callMethod(CircleService.class, "addMember", UUID.class, UUID.class, byte[].class)
                .because("if addMember is renamed or its parameters change, the rule above must change with it");
        rule.check(LINDEN_CLASSES);
    }

    @Test
    @DisplayName("every package is @NullMarked – otherwise its @Nullable marks mean nothing and null checks stay silent")
    void everyPackage_isNullMarked() {
        // given – the packages that hold our classes (core, api, app and the Keycloak adapter)
        Set<String> unmarked = LINDEN_CLASSES.stream()
                .map(JavaClass::getPackage)
                .filter(javaPackage -> !javaPackage.isAnnotatedWith(NullMarked.class))
                .map(JavaPackage::getName)
                .collect(Collectors.toCollection(TreeSet::new));

        // then
        assertThat(unmarked)
                .as("packages without a package-info.java carrying @NullMarked – add one, like core/circle/package-info.java")
                .isEmpty();
    }
}

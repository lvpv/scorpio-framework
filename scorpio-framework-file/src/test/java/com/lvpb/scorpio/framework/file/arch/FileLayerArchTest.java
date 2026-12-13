package com.lvpb.scorpio.framework.file.arch;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * L1 file 边界：零 HTTP 注解、零 JDBC。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class FileLayerArchTest {

    private static JavaClasses production;

    @BeforeAll
    static void importProduction() {
        production = new ClassFileImporter().importPackages("com.lvpb.scorpio.framework.file");
    }

    @Test
    void noWebBindAnnotations() {
        ArchRule rule = noClasses()
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(pkg("org", "springframework", "web", "bind", "annotation"))
                .because("L1 file 零 HTTP");
        rule.check(production);
    }

    @Test
    void noSpringJdbc() {
        ArchRule rule = noClasses()
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(pkg("org", "springframework", "jdbc"))
                .because("L1 file 零 JDBC");
        rule.check(production);
    }

    /** 包名在运行时拼出来，规则文本本身不写进源码字面量。 */
    private static String pkg(String... parts) {
        return String.join(".", parts) + "..";
    }
}

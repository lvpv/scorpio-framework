package com.lvpb.scorpio.framework.datasource.arch;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;

/**
 * 生产代码边界：零业务表，core 不自动装配。
 *
 * <p>挂在 reactor 末模块；直接读各模块 {@code target/classes}，避免把 L3 放进运行
 * classpath（Redis 自动配置会干扰其它契约测试）。原 {@code scorpio-framework-test} 已删。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
class ProductionBoundaryArchTest {

    /** 生产类不得标注 MyBatis 表映射 */
    @Test
    void noBusinessTables() throws IOException {
        rule(noClasses()
                .should()
                .beAnnotatedWith("com.baomidou.mybatisplus.annotation.TableName")
                .because("L1 生产代码零业务表"));
    }

    /** 生产类不得实现 MyBatis Mapper */
    @Test
    void noMappers() throws IOException {
        rule(noClasses()
                .should()
                .implement("com.baomidou.mybatisplus.core.mapper.BaseMapper")
                .because("L1 生产代码零 Mapper"));
    }

    /** core 不得成为 Boot 自动配置 */
    @Test
    void coreHasNoAutoConfiguration() throws IOException {
        rule(noClasses()
                .that()
                .resideInAPackage("com.lvpb.scorpio.framework.core..")
                .should()
                .beAnnotatedWith(AutoConfiguration.class)
                .because("core 零 Boot 自动装配"));
    }

    private static void rule(ArchRule archRule) throws IOException {
        JavaClasses classes = new ClassFileImporter().importPaths(moduleOutputs());
        assertThat(classes).isNotEmpty();
        archRule.check(classes);
    }

    private static List<Path> moduleOutputs() throws IOException {
        Path root = Path.of("..").toAbsolutePath().normalize();
        List<Path> paths = new ArrayList<>();
        try (var dirs = Files.list(root)) {
            dirs.filter(path -> path.getFileName().toString().startsWith("scorpio-framework-"))
                    .map(path -> path.resolve("target/classes"))
                    .filter(Files::isDirectory)
                    .forEach(paths::add);
        }
        assertThat(paths).isNotEmpty();
        return paths;
    }
}

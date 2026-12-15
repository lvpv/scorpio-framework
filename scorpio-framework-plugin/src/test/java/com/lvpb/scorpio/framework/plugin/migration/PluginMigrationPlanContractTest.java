package com.lvpb.scorpio.framework.plugin.migration;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 迁移计划把连字符换成下划线，表名必须是未加引号的标识符。
 */
class PluginMigrationPlanContractTest {

    @Test
    void hyphenatedIdBecomesALegalHistoryTable() {
        PluginMigrationPlan plan = PluginMigrationPlan.of("hr-attendance");
        assertThat(plan.historyTable()).isEqualTo("scorpio_plugin_hr_attendance_history");
        assertThat(plan.historyTable()).matches("[A-Za-z_][A-Za-z0-9_]*");
        assertThat(plan.location()).isEqualTo("classpath:db/plugin/hr-attendance/");
    }

    @Test
    void rejectsIdThatCannotNameATable() {
        assertThatThrownBy(() -> PluginMigrationPlan.of("HR"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED);
        assertThatThrownBy(() -> PluginMigrationPlan.of("a"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED);
    }
}

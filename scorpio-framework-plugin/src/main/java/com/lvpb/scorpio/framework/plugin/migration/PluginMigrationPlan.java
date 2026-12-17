package com.lvpb.scorpio.framework.plugin.migration;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import java.util.Objects;

/**
 * 迁移计划三元组。本模块不执行 Flyway。表名把连字符换成下划线，并校验为未加引号的标识符。
 *
 * @param pluginId     插件 ID
 * @param location     classpath 位置
 * @param historyTable 历史表名
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record PluginMigrationPlan(String pluginId, String location, String historyTable) {

    /**
     * @param pluginId 插件 ID
     * @return 计划
     */
    public static PluginMigrationPlan of(String pluginId) {
        if (Objects.isNull(pluginId) || !pluginId.matches("[a-z0-9-]{3,64}")) {
            throw new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED,
                    "插件 id 不能生成迁移计划: " + pluginId);
        }
        String token = pluginId.replace('-', '_');
        String table = PluginConstants.HISTORY_TABLE_PREFIX + token + "_history";
        if (!table.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new FrameworkException(PluginReason.PLUGIN_DESCRIPTOR_VALIDATION_FAILED,
                    "历史表名非法: " + table);
        }
        return new PluginMigrationPlan(pluginId,
                "classpath:" + PluginConstants.MIGRATION_PATH_PREFIX + pluginId + "/",
                table);
    }
}

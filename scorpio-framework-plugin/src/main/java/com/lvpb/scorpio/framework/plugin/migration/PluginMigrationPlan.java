package com.lvpb.scorpio.framework.plugin.migration;

import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;

/**
 * 插件迁移计划（38 号 Q6——纯三元组模型，不执行）。
 *
 * <p><b>framework 职责终点</b>：生成此模型。{" "}
 * <b>system 执行义务</b>（SPI javadoc 契约）：Flyway 执行+失败保留现场
 * 不自动 clean/repair+独立历史表。fail 语义：迁移失败该插件停 FAILED
 * 不得进入 ACTIVE——宿主与其他插件继续跑（45 号问题 9 根治）。</p>
 *
 * <p><b>classpath 自包含</b>（Q6 用户确认）：location 锚定插件 jar 内
 * 的 {@code db/plugin/{id}/}——代码+schema 一个 jar 走天下，与签名覆盖
 * manifest+文件摘要的自包含验证模型配套。</p>
 *
 * @param pluginId     插件 ID
 * @param location     迁移位置（classpath:db/plugin/{id}/）
 * @param historyTable 独立历史表（scorpio_plugin_{id}_history）
 * @author lvpb
 */
public record PluginMigrationPlan(String pluginId, String location, String historyTable) {

    /**
     * 从插件 ID 生成计划（约定形态——锚定与历史表名自动推导）。
     *
     * @param pluginId 插件 ID
     * @return 迁移计划
     */
    public static PluginMigrationPlan of(String pluginId) {
        return new PluginMigrationPlan(pluginId,
                "classpath:" + PluginConstants.MIGRATION_PATH_PREFIX + pluginId + "/",
                PluginConstants.HISTORY_TABLE_PREFIX + pluginId + "_history");
    }
}

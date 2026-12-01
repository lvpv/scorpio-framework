package com.lvpb.scorpio.framework.log.spi;

import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;

import java.util.List;

/**
 * 日志存储 SPI（39 号 Q6——Store SPI 模式第十一次应用）。
 *
 * <p><b>职责边界</b>：框架只定义写面窄口，官方 mybatis 实现随
 * system 层交付，业务自建 Bean 恒优先（装配层 {@code @ConditionalOnMissingBean}）。
 * 三表 append-only（无 del_flag 无 update——36 号决策⑨防篡改第一道），
 * 表结构归 system 层。</p>
 *
 * <p><b>缺席防线</b>：Store 缺席时模块不装配 + WARN（S-Degrade 家族——
 * 审计是增强非必需，不炸启动；编程式 API 调用时报
 * {@code LOG_STORE_UNAVAILABLE}）。</p>
 *
 * @author lvpb
 */
public interface LogStore {

    /**
     * 保存操作日志（SYNC 直写 / ASYNC 批量均落此面）。
     *
     * @param entry 操作日志条目
     */
    void saveOperation(OperationLogEntry entry);

    /**
     * 批量保存操作日志（ASYNC 批量通道——同事务批量插入）。
     *
     * @param entries 条目列表（非空）
     */
    void saveBatch(List<OperationLogEntry> entries);

    /**
     * 保存登录日志。
     *
     * @param entry 登录日志条目
     */
    void saveLogin(LoginLogEntry entry);

    /**
     * 保存安全日志。
     *
     * @param entry 安全日志条目
     */
    void saveSecurity(SecurityLogEntry entry);
}

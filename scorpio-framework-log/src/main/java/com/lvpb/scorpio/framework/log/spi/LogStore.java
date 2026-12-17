package com.lvpb.scorpio.framework.log.spi;

import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;

import java.util.List;

/**
 * 日志存储 SPI（Store SPI 模式第十一次应用）。
 *
 * <p><b>职责边界</b>：框架只定义写面窄口，官方 mybatis 实现随
 * system 层交付，业务自建 Bean 恒优先（装配层 {@code @ConditionalOnMissingBean}）。
 * 三表 append-only（无 del_flag 无 update——防篡改第一道），
 * 表结构归 system 层。</p>
 *
 * <p><b>缺席防线</b>：没有业务实现时装配 {@code Slf4jLogStore}，
 * 审计打结构化日志并 WARN，不落库、不阻止启动。</p>
 *
 * @author lvpb
 * @since 2026-12-02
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

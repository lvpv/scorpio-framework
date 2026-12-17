package com.lvpb.scorpio.framework.log.store;

import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 无落库实现时的降级存储：把审计条目打成结构化日志，不建表、不丢注解。
 *
 * <p>业务方注册自己的 {@link LogStore} 后本实现不装配。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class Slf4jLogStore implements LogStore {

    private static final Logger log = LoggerFactory.getLogger("scorpio.audit");

    /**
     * 保存操作。
     *
     * @param entry 条目
     */
    @Override
    public void saveOperation(OperationLogEntry entry) {
        log.info("operation {}", entry);
    }

    /**
     * 保存批量。
     *
     * @param entries 条目
     */
    @Override
    public void saveBatch(List<OperationLogEntry> entries) {
        for (OperationLogEntry entry : entries) {
            saveOperation(entry);
        }
    }

    /**
     * 保存登录。
     *
     * @param entry 条目
     */
    @Override
    public void saveLogin(LoginLogEntry entry) {
        log.info("login {}", entry);
    }

    /**
     * 保存安全。
     *
     * @param entry 条目
     */
    @Override
    public void saveSecurity(SecurityLogEntry entry) {
        log.warn("security {}", entry);
    }
}

package com.lvpb.scorpio.example.genericlog;

import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;

/**
 * 内存 LogStore（验证采集/投递；表结构归 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class InMemoryLogStore implements LogStore {

    private final List<OperationLogEntry> operations = new CopyOnWriteArrayList<>();
    private final List<LoginLogEntry> logins = new CopyOnWriteArrayList<>();
    private final List<SecurityLogEntry> securities = new CopyOnWriteArrayList<>();

    @Override
    public void saveOperation(OperationLogEntry entry) {
        operations.add(entry);
    }

    @Override
    public void saveBatch(List<OperationLogEntry> entries) {
        operations.addAll(entries);
    }

    @Override
    public void saveLogin(LoginLogEntry entry) {
        logins.add(entry);
    }

    @Override
    public void saveSecurity(SecurityLogEntry entry) {
        securities.add(entry);
    }

    /**
     * @return 操作日志快照
     */
    public List<OperationLogEntry> operations() {
        return Collections.unmodifiableList(new ArrayList<>(operations));
    }

    /**
     * 清空（测试隔离）。
     */
    public void clear() {
        operations.clear();
        logins.clear();
        securities.clear();
    }
}

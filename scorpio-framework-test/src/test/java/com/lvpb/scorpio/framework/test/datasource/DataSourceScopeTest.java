package com.lvpb.scorpio.framework.test.datasource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import com.lvpb.scorpio.framework.datasource.manager.DataSourceScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 切库原语：栈式嵌套 + 事务边界 fail-fast。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class DataSourceScopeTest {

    /** 清理 ThreadLocal 与测试用事务标志 */
    @AfterEach
    void cleanUp() {
        DynamicDataSourceContextHolder.clear();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    /** try-with 切库后 close 恢复外层 key */
    @Test
    void switchesAndRestoresStackNesting() {
        try (DataSourceScope outer = DataSourceScope.use("master")) {
            assertThat(DynamicDataSourceContextHolder.peek()).isEqualTo("master");
            try (DataSourceScope inner = DataSourceScope.use("slave_1")) {
                assertThat(DynamicDataSourceContextHolder.peek()).isEqualTo("slave_1");
            }
            assertThat(DynamicDataSourceContextHolder.peek()).isEqualTo("master");
        }
        assertThat((DynamicDataSourceContextHolder.peek() == null || DynamicDataSourceContextHolder.peek().isBlank())).isTrue();
    }

    /** 事务激活且 key 变更 → FrameworkException */
    @Test
    void failsFastWhenSwitchingInsideActiveTransaction() {
        try (DataSourceScope ignored = DataSourceScope.use("master")) {
            TransactionSynchronizationManager.setActualTransactionActive(true);
            assertThatThrownBy(() -> DataSourceScope.use("tenant_42"))
                    .isInstanceOf(FrameworkException.class)
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(DataSourceReason.TRANSACTION_DATASOURCE_CONFLICT);
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    /** 事务内同 key 放行 */
    @Test
    void allowsSameKeySwitchInsideTransaction() {
        try (DataSourceScope ignored = DataSourceScope.use("master")) {
            TransactionSynchronizationManager.setActualTransactionActive(true);
            assertThatCode(() -> DataSourceScope.use("master")).doesNotThrowAnyException();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    /** 无事务时任意切换放行 */
    @Test
    void allowsAnySwitchOutsideTransaction() {
        try (DataSourceScope ignored = DataSourceScope.use("master")) {
            assertThatCode(() -> DataSourceScope.use("slave_1")).doesNotThrowAnyException();
        }
    }
}

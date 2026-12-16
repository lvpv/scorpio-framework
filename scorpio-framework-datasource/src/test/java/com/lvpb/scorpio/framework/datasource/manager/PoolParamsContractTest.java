package com.lvpb.scorpio.framework.datasource.manager;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;
import org.junit.jupiter.api.Test;

class PoolParamsContractTest {

    private final DynamicDataSourceManager manager =
            new DynamicDataSourceManager(mock(DynamicRoutingDataSource.class), null);

    @Test
    void invalidPoolRaisesFrameworkReason() {
        assertThatThrownBy(() -> manager.validatePoolParams(1, 1, 0, 1000, false, null))
                .isInstanceOf(FrameworkException.class)
                .satisfies(ex -> assertThatReason((FrameworkException) ex));
    }

    @Test
    void testWhileIdleRequiresValidationQuery() {
        assertThatThrownBy(() -> manager.validatePoolParams(1, 1, 5, 1000, true, "  "))
                .isInstanceOf(FrameworkException.class);
    }

    private static void assertThatReason(FrameworkException ex) {
        if (ex.getReason() != DataSourceReason.POOL_CONFIG_INVALID) {
            throw new AssertionError("expected POOL_CONFIG_INVALID, got " + ex.getReason());
        }
    }
}

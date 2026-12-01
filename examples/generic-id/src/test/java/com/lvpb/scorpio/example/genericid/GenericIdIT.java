package com.lvpb.scorpio.example.genericid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.id.exception.IdReason;
import com.lvpb.scorpio.framework.id.service.ScorpioIdService;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 id：缺省不引 JDBC store，nextId 兜底可用；格式化需 store。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericIdIT {

    /** ID 门面 */
    @Autowired
    private ScorpioIdService idService;

    /** 连续取号零重复 */
    @Test
    void nextIdUniqueWithoutJdbcStore() {
        Set<Long> ids = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            assertThat(ids.add(idService.nextId())).isTrue();
        }
    }

    /** 无 RangeStore 时 nextFormatted 明确失败，规则表不在本 jar */
    @Test
    void nextFormattedRequiresStore() {
        assertThatThrownBy(() -> idService.nextFormatted(1L, "po", "PO", 6))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(IdReason.ID_ENGINE_UNAVAILABLE);
    }
}

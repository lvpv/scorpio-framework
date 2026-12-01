package com.lvpb.scorpio.example.genericlog;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 log：内存 Store + @OperationLog SYNC 落条。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericLogIT {

    @Autowired
    private DemoOrderService orderService;

    @Autowired
    private InMemoryLogStore store;

    @BeforeEach
    void clear() {
        store.clear();
    }

    /** 切面采集并 SYNC 写入 Store */
    @Test
    void operationLogWritesToStore() {
        assertThat(orderService.create("PO-77")).isEqualTo("created:PO-77");
        assertThat(store.operations()).hasSize(1);
        OperationLogEntry entry = store.operations().getFirst();
        assertThat(entry.moduleCode()).isEqualTo("order");
        assertThat(entry.operationType()).isEqualTo("CREATE");
        assertThat(entry.status()).isTrue();
        assertThat(entry.requestParams()).isNull();
    }
}

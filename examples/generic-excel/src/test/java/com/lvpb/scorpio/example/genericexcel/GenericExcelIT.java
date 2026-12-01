package com.lvpb.scorpio.example.genericexcel;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.excel.service.ExcelService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 excel：同步注解导出产出 xlsx 字节。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericExcelIT {

    @Autowired
    private ExcelService excelService;

    /** VO 注解导出非空 xlsx */
    @Test
    void annotatedExportProducesWorkbookBytes() {
        byte[] bytes = excelService.export(
                List.of(new DemoOrderRow("PO-1", 100), new DemoOrderRow("PO-2", 200)),
                DemoOrderRow.class);
        assertThat(bytes).isNotEmpty();
        // ZIP/OOXML 魔数 PK
        assertThat(bytes[0]).isEqualTo((byte) 'P');
        assertThat(bytes[1]).isEqualTo((byte) 'K');
    }
}

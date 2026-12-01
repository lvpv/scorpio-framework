package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.excel.annotation.ExcelColumn;
import com.lvpb.scorpio.framework.excel.annotation.ExcelExport;
import com.lvpb.scorpio.framework.excel.service.ExcelService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 excel 探针：同步注解导出（任务台账归 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/excel")
public class PlatformExcelController {

    private final ExcelService excelService;

    /**
     * @param excelService 导出门面
     */
    public PlatformExcelController(ExcelService excelService) {
        this.excelService = excelService;
    }

    /**
     * 导出两行样例表。
     *
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        byte[] bytes = excelService.export(
                List.of(new SliceExportRow("A-1", 10), new SliceExportRow("A-2", 20)),
                SliceExportRow.class);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("bytes", bytes.length);
        body.put("ooXml", bytes.length > 1 && bytes[0] == 'P' && bytes[1] == 'K');
        return ActionResult.success(body);
    }

    /**
     * 切片导出行。
     */
    @ExcelExport(sheetName = "apps", fileName = "apps")
    public static class SliceExportRow {

        @ExcelColumn(value = "应用", order = 1)
        private final String appKey;

        @ExcelColumn(value = "版本", order = 2)
        private final long version;

        /**
         * @param appKey  应用键
         * @param version 版本
         */
        public SliceExportRow(String appKey, long version) {
            this.appKey = appKey;
            this.version = version;
        }

        public String getAppKey() {
            return appKey;
        }

        public long getVersion() {
            return version;
        }
    }
}

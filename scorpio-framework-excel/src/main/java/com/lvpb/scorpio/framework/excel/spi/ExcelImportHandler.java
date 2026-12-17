package com.lvpb.scorpio.framework.excel.spi;

import java.util.List;

/**
 * 导入处理器 SPI（批量消费，单行失败不阻断）。
 *
 * <p><b>契约</b>：批量 200 行一批（可配）；单行失败不阻断其他行（返回行级结果，
 * 错误行进错误报告）；唯一键/状态机/权限归业务（5.3 边界——框架不越权）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface ExcelImportHandler {

    /**
     * 处理器注册键（配置表 import_handler_code 引用此值）。
     *
     * @return code
     */
    String code();

    /**
     * 批量消费（一批一行级结果列表——序与入参一致）。
     *
     * @param context 导入上下文
     * @param batch 批次（已过校验的有效行）
     * @return 行级结果（null=成功；非 null=该行失败原因进错误报告）
     */
    List<ExcelRowError> handle(ExcelImportContext context, List<ExcelImportRow> batch);
}

package com.lvpb.scorpio.framework.excel.spi;

/**
 * 导出行接收器（32 号 Q3——数据源流式逐行写的通道）。
 *
 * <p>数据源内部迭代分页拉取，每行一调——<b>绝不返回 List</b>（修 forge 问题 7
 * 全量加载）。写出行数经 {@link #written()} 上报（进度锚）。</p>
 *
 * @author lvpb
 */
public interface ExcelRowSink {

    /**
     * 写一行（key=字段名 value=单元格值——列序由列模型定，行数据无序要求）。
     *
     * @param row 行数据
     */
    void write(java.util.Map<String, Object> row);

    /**
     * 已写出行数（进度上报锚）。
     *
     * @return 行数
     */
    long written();
}

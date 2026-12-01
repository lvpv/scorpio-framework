package com.lvpb.scorpio.framework.excel.spi;

import java.util.List;

/**
 * 导出数据源 SPI（32 号 Q3——注册式替代 Bean+Method 反射，修 forge RCE 问题 6）。
 *
 * <p><b>安全边界</b>：配置表只存 {@link #code()}——引用启动时已注册的 SPI Bean
 * （编译期存在），配置改不了代码执行路径。<b>数据源内部必须执行租户+数据权限</b>
 * （SPI 契约条款——39 号 5.2）。{@link #export} 经 {@link ExcelRowSink} 逐行流式。</p>
 *
 * @author lvpb
 */
public interface ExcelDataSource {

    /**
     * 数据源注册键（配置表 data_source_code 引用此值）。
     *
     * @return code
     */
    String code();

    /**
     * 列定义（动态导出的列模型）。
     *
     * @return 列集
     */
    List<ExcelColumnDefinition> definition();

    /**
     * 流式导出（逐行写 sink——不返回 List）。
     *
     * @param context 查询上下文
     * @param sink    行接收器
     */
    void export(ExcelQueryContext context, ExcelRowSink sink);
}

package com.lvpb.scorpio.framework.expression.spi;

/**
 * 跨对象取值 Provider SPI（35 号 Q5——LOOKUP 公式的数据通道）。
 *
 * <p><b>契约条款</b>（业务实现义务）：</p>
 * <ol>
 *   <li><b>数据权限强制</b>——实现必须执行租户+行级数据权限
 *       （datapermission 链；不接受 SQL——只按 objectCode/relationCode/
 *       fieldCode 取数）；</li>
 *   <li><b>返回值脱敏</b>——必须过字段脱敏（调用方上下文）；</li>
 *   <li>查询超时与最大行数限制由框架统一施加。</li>
 * </ol>
 *
 * @author lvpb
 */
public interface LookupDataProvider {

    /**
     * 跨对象取值。
     *
     * @param request 取值请求（objectCode+fieldCode+关联条件）
     * @return 值（null=未命中）
     */
    Object lookup(LookupRequest request);

    /**
     * 取值请求（结构化——公式只产出此形态不产 SQL）。
     *
     * @param objectCode 关联对象编码
     * @param fieldCode  取值字段
     * @param condition  关联条件值（null=按主键）
     */
    record LookupRequest(String objectCode, String fieldCode, Object condition) {
    }
}

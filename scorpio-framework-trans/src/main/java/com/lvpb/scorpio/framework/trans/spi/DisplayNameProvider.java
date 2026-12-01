package com.lvpb.scorpio.framework.trans.spi;

import java.util.Collection;
import java.util.Map;

/**
 * 展示名翻译数据源 SPI（33 号 Q3——任意关联表场景的正主）。
 *
 * <p><b>设计语义</b>：{@code type()} 是开放注册键（Q3 裁决常量预置不强制
 * ——TransConstants.TYPE_USER 等仅为参考锚，业务起 {@code "project"} 任意名
 * 正常工作）；框架收集阶段天然聚合，<b>无单值方法</b>——单值只是
 * {@code batchNames(List.of(id))} 的退化场景。</p>
 *
 * <p><b>回源位置不限</b>（Q1-Ext 微服务三层方案）：本地库直查/包装 feign
 * 调远端服务均可——SPI 只约定批量接口，缓存层（cache 模块 Redis 共享）
 * 让远端回源只在 miss 时发生。</p>
 *
 * <p><b>租户契约</b>：实现方必须自行应用租户隔离（从 TenantContext 取
 * 当前租户过滤查询——框架不传租户参数，与 excel ExcelDataSource 同款
 * SPI 契约条款）。</p>
 *
 * @author lvpb
 */
public interface DisplayNameProvider {

    /**
     * 类型注册键（与 @TranslateField.type 对应；同 type 多实现 Bean
     * 冲突 fail-fast——启动期 Registry 校验）。
     *
     * @return 类型键
     */
    String type();

    /**
     * 批量取名（框架唯一调用的数据方法——已去重的 miss 值集）。
     *
     * @param ids 主键集
     * @return id→名称映射（查不到的不进 Map——按未知值策略处理）
     */
    Map<String, String> batchNames(Collection<String> ids);
}

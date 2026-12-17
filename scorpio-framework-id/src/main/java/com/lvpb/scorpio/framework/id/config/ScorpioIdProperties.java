package com.lvpb.scorpio.framework.id.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * id 模块配置面（<b>极窄自有面</b>）。
 *
 * <p><b>配置分工</b>：CosId 的引擎配置（stores/machine/
 * generators/codec）<b>直接用 cosid.* 原生前缀</b>——双层桥接是自欺
 * （嵌套映射灾难+排障穿透两层+文档双份）；本配置面只承载 scorpio 特有
 * 的治理项（MP 桥开关/格式化缺省/动态注册缓存上限）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@ConfigurationProperties(prefix = "scorpio.id")
public class ScorpioIdProperties {

    /**
     * 模块总开关（缺省 true——关闭时门面调用报 ID_NOT_ENABLED）
     */
    private boolean enabled = true;

    /**
     * MP 桥开关（缺省 true——ScorpioIdentifierGenerator 接管
     * @TableId(ASSIGN_ID) 全局主键生成；关闭则 MP 用内建雪花）
     */
    private boolean mybatisBridgeEnabled = true;

    /**
     * 动态号段注册表容量上限（bizKey → SegmentGenerator 的缓存上限；
     * 缺省 1000——超限抛 IllegalStateException 防内存失控）
     */
    private int dynamicRegistryMaxSize = 1000;

    /**
     * 单号格式化缺省长度（nextFormatted 无显式配置时的补零位数；缺省 6）
     */
    private int defaultSequenceLength = 6;
}
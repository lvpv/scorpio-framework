package com.lvpb.scorpio.framework.plugin.feature;

/**
 * 功能门禁 SPI（38 号 Q3——功能开关的判定面）。
 *
 * <p><b>两实现</b>：CommunityFeatureGate（缺省——无许可文件：非 ee. 全开、
 * ee. 全关[安全缺省：删许可文件不解锁]）/ RuntimeLicenseFeatureGate
 * （许可驱动——Q4）。业务可自定义（如按租户的插件启用状态门禁——
 * 45 号问题 13 租户级启用模型在业务层实现后接入）。</p>
 *
 * <p><b>实现义务</b>：isEnabled 应为内存判定（map 查找纳秒级）——
 * 四点门禁的调用频率覆盖全部执行路径，远程调用的 Gate 实现会拖垮全系统。</p>
 *
 * @author lvpb
 */
public interface FeatureGate {

    /**
     * 功能是否开放。
     *
     * @param featureCode 功能码
     * @return true 开放
     */
    boolean isEnabled(String featureCode);

    /**
     * 当前版本（community/enterprise——自知与许可报告用）。
     *
     * @return 版本名
     */
    String edition();
}

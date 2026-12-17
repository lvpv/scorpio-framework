package com.lvpb.scorpio.framework.plugin.feature;

/**
 * 功能门禁。实现应是内存判定。缺省 {@link CommunityFeatureGate}：非 {@code ee.} 开放，{@code ee.} 关闭。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface FeatureGate {

    /**
     * @param featureCode 功能码
     * @return 是否开放
     */
    boolean isEnabled(String featureCode);

    /**
     * @return community 或 enterprise
     */
    String edition();
}

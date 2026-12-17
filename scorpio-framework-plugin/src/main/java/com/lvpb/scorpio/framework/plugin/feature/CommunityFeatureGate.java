package com.lvpb.scorpio.framework.plugin.feature;

import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import java.util.Objects;

/**
 * 社区缺省门禁（无许可文件时的安全缺省）。
 *
 * <p><b>判定规则</b>：非 {@code ee.} 功能全部启用、{@code ee.} 功能全部
 * 关闭——社区版开箱即用且安全方向保守（删许可文件不能解锁企业功能）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class CommunityFeatureGate implements FeatureGate {

    /**
     * 是否已启用。
     *
     * {@inheritDoc}
     *
     * @param featureCode 功能编码
     * @return 是否成立
     */
    @Override
    public boolean isEnabled(String featureCode) {
        return Objects.isNull(featureCode) || !featureCode.startsWith(PluginConstants.ENTERPRISE_FEATURE_PREFIX);
    }

    /**
     * 返回版本或形态。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String edition() {
        return "community";
    }
}

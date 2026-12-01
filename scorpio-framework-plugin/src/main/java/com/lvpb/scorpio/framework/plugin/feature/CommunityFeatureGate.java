package com.lvpb.scorpio.framework.plugin.feature;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;

/**
 * 社区缺省门禁（38 号 Q3——无许可文件时的安全缺省）。
 *
 * <p><b>判定规则</b>：非 {@code ee.} 功能全部启用、{@code ee.} 功能全部
 * 关闭——社区版开箱即用且安全方向保守（删许可文件不能解锁企业功能）。</p>
 *
 * @author lvpb
 */
public class CommunityFeatureGate implements FeatureGate {

    @Override
    public boolean isEnabled(String featureCode) {
        return ObjectUtil.isNull(featureCode) || !featureCode.startsWith(PluginConstants.ENTERPRISE_FEATURE_PREFIX);
    }

    @Override
    public String edition() {
        return "community";
    }
}

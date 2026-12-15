package com.lvpb.scorpio.framework.plugin.license;

import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.feature.CommunityFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;

import java.util.List;
import java.util.Set;

/**
 * 把已通过的许可载荷变成内存门禁。失败决策退回 {@link CommunityFeatureGate}。
 */
public final class LicenseFeatureGate implements FeatureGate {

    private final Set<String> enterpriseFeatures;

    private LicenseFeatureGate(List<String> featureCodes) {
        this.enterpriseFeatures = Set.copyOf(featureCodes == null ? List.of() : featureCodes);
    }

    /**
     * @param decision 验签结果
     * @return 企业门禁或社区门禁
     */
    public static FeatureGate fromDecision(LicenseDecision decision) {
        if (decision == null || decision.useCommunity() || decision.payload() == null) {
            return new CommunityFeatureGate();
        }
        return new LicenseFeatureGate(decision.payload().featureCodes());
    }

    @Override
    public boolean isEnabled(String featureCode) {
        if (featureCode == null || featureCode.isBlank()) {
            return false;
        }
        if (!featureCode.startsWith(PluginConstants.ENTERPRISE_FEATURE_PREFIX)) {
            return true;
        }
        return enterpriseFeatures.contains(featureCode);
    }

    @Override
    public String edition() {
        return "enterprise";
    }
}

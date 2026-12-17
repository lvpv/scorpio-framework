package com.lvpb.scorpio.framework.plugin.license;

import com.lvpb.scorpio.framework.plugin.constant.PluginConstants;
import com.lvpb.scorpio.framework.plugin.feature.CommunityFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.util.StringUtils;

/**
 * 把已通过的许可载荷变成内存门禁。失败决策退回 {@link CommunityFeatureGate}。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class LicenseFeatureGate implements FeatureGate {

    private final Set<String> enterpriseFeatures;

    private LicenseFeatureGate(List<String> featureCodes) {
        this.enterpriseFeatures = Set.copyOf(Objects.isNull(featureCodes) ? List.of() : featureCodes);
    }

    /**
     * @param decision 验签结果
     * @return 企业门禁或社区门禁
     */
    public static FeatureGate fromDecision(LicenseDecision decision) {
        if (Objects.isNull(decision) || decision.useCommunity() || Objects.isNull(decision.payload())) {
            return new CommunityFeatureGate();
        }
        return new LicenseFeatureGate(decision.payload().featureCodes());
    }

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
        if (!StringUtils.hasText(featureCode)) {
            return false;
        }
        if (!featureCode.startsWith(PluginConstants.ENTERPRISE_FEATURE_PREFIX)) {
            return true;
        }
        return enterpriseFeatures.contains(featureCode);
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
        return "enterprise";
    }
}

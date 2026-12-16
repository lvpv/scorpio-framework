package com.lvpb.scorpio.framework.outbound.policy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties;
import com.lvpb.scorpio.framework.outbound.constant.OutboundConstants;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * yml {@code scorpio.outbound.rules} 内存白名单。算合法策略源，不需要 Redis 或数据库。
 *
 * <p>行一律先规范化 host。私网与端口合法性由快照启动校验兜底。</p>
 *
 * @author lvpb
 */
public final class YmlOutboundWhitelistStore implements OutboundWhitelistStore {

    private final List<ScorpioOutboundProperties.RuleSpec> specs;

    /**
     * @param specs 配置行（可空）
     */
    public YmlOutboundWhitelistStore(List<ScorpioOutboundProperties.RuleSpec> specs) {
        this.specs = specs == null ? List.of() : List.copyOf(specs);
    }

    @Override
    public List<OutboundWhitelistRule> listRules() {
        List<OutboundWhitelistRule> rules = new ArrayList<>();
        for (ScorpioOutboundProperties.RuleSpec spec : specs) {
            rules.add(toRule(spec));
        }
        return List.copyOf(rules);
    }

    @Override
    public List<OutboundSceneControl> listSceneControls() {
        return List.of();
    }

    private static OutboundWhitelistRule toRule(ScorpioOutboundProperties.RuleSpec spec) {
        if (spec == null || (spec.getScene() == null || spec.getScene().isBlank()) || (spec.getHost() == null || spec.getHost().isBlank())) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "yml 规则缺少 scene 或 host");
        }
        String protocol = (spec.getProtocol() == null || spec.getProtocol().isBlank() ? "https" : spec.getProtocol()).trim().toLowerCase(Locale.ROOT);
        if (!"http".equals(protocol) && !"https".equals(protocol)) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "协议仅支持 http/https");
        }
        String host = canonicalHost(spec.getHost());
        int portStart;
        int portEnd;
        if (spec.getPortStart() != null || spec.getPortEnd() != null) {
            if (spec.getPortStart() == null || spec.getPortEnd() == null) {
                throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "端口范围需同时给出起止");
            }
            portStart = spec.getPortStart();
            portEnd = spec.getPortEnd();
        } else if (spec.getPort() != null) {
            portStart = spec.getPort();
            portEnd = spec.getPort();
        } else {
            int defaultPort = "https".equals(protocol) ? 443 : 80;
            portStart = defaultPort;
            portEnd = defaultPort;
        }
        String scope = (spec.getScopeType() == null || spec.getScopeType().isBlank() ? OutboundWhitelistRule.SCOPE_PLATFORM : spec.getScopeType())
                .trim()
                .toUpperCase(Locale.ROOT);
        if (!OutboundWhitelistRule.SCOPE_PLATFORM.equals(scope)
                && !OutboundWhitelistRule.SCOPE_TENANT.equals(scope)) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "scopeType 仅支持 PLATFORM/TENANT");
        }
        Long tenantId = spec.getTenantId();
        if (OutboundWhitelistRule.SCOPE_PLATFORM.equals(scope)) {
            if (tenantId == null) {
                tenantId = OutboundConstants.PLATFORM_TENANT_ID;
            }
        } else if (tenantId == null) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "TENANT 规则必须给出 tenantId");
        }
        return new OutboundWhitelistRule(tenantId, scope, spec.getScene().trim(), protocol, host,
                portStart, portEnd, spec.isAllowPrivate(), spec.isAllowHttp(), spec.isEnabled());
    }

    private static String canonicalHost(String raw) {
        try {
            return OutboundUrlNormalizer.canonicalHost(raw);
        } catch (FrameworkException ex) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID,
                    "yml 规则 host 无法规范化: " + raw, ex);
        }
    }
}

package com.lvpb.scorpio.framework.outbound.policy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.config.OutboundProfile;
import com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.outbound.scene.OutboundSceneDefinition;
import com.lvpb.scorpio.framework.outbound.scene.OutboundSceneRegistry;
import com.lvpb.scorpio.framework.outbound.security.OutboundIpAddressClassifier;
import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import org.jspecify.annotations.Nullable;

import java.net.InetAddress;
import java.util.List;
import java.util.Objects;

/**
 * 出站放行判断。
 *
 * <p>{@link OutboundProfile#PUBLIC} 只放行公网 HTTPS。strict/platform 只放行
 * 当前租户可见的白名单命中，并执行场景的 allowHttp / allowPrivateByPlatformRule。
 * BLOCKED 在任何档位都先拒绝。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class OutboundPolicyResolver {

    private final OutboundWhitelistSnapshot snapshot;
    private final ScorpioOutboundProperties properties;
    private final OutboundSceneRegistry sceneRegistry;

    /**
     * 构造注入。
     *
     * @param snapshot      白名单快照
     * @param properties    配置（档位）
     * @param sceneRegistry 场景注册表
     */
    public OutboundPolicyResolver(OutboundWhitelistSnapshot snapshot,
                                  ScorpioOutboundProperties properties,
                                  OutboundSceneRegistry sceneRegistry) {
        this.snapshot = snapshot;
        this.properties = properties;
        this.sceneRegistry = sceneRegistry;
    }

    /**
     * 校验出站目标。
     *
     * @param scene    场景码
     * @param target   规范化目标
     * @param tenantId 当前租户；null 只用 PLATFORM 行
     * @return 放行上下文
     */
    public ValidatedOutbound validate(String scene, OutboundUrlNormalizer.NormalizedTarget target,
                                     @Nullable Long tenantId) {
        OutboundSceneDefinition definition = sceneRegistry.definitionOf(scene);
        if (Objects.isNull(definition)) {
            throw new FrameworkException(OutboundReason.OUTBOUND_SCENE_UNKNOWN);
        }
        OutboundProfile profile = Objects.isNull(properties.getProfile())
                ? OutboundProfile.STRICT : properties.getProfile();
        if (profile == OutboundProfile.PUBLIC) {
            return validatePublic(scene, target);
        }
        List<InetAddress> addresses =
                OutboundIpAddressClassifier.resolveAndAssertNotBlocked(target.host());
        List<OutboundWhitelistRule> matched = snapshot.match(
                scene, target.scheme(), target.host(), target.port(), tenantId);
        if (matched.isEmpty()) {
            throw new FrameworkException(OutboundReason.OUTBOUND_NOT_WHITELISTED);
        }
        if ("http".equals(target.scheme())
                && !(definition.allowHttp() && matched.stream().anyMatch(OutboundWhitelistRule::allowHttp))) {
            throw new FrameworkException(OutboundReason.OUTBOUND_HTTP_FORBIDDEN);
        }
        boolean privateHit = addresses.stream().anyMatch(address ->
                OutboundIpAddressClassifier.classify(address) == OutboundIpAddressClassifier.AddressType.PRIVATE);
        boolean allowPrivate = false;
        if (privateHit) {
            allowPrivate = definition.allowPrivateByPlatformRule()
                    && matched.stream().anyMatch(rule ->
                    OutboundWhitelistRule.SCOPE_PLATFORM.equals(rule.scopeType()) && rule.allowPrivate());
            if (!allowPrivate) {
                throw new FrameworkException(OutboundReason.OUTBOUND_PRIVATE_FORBIDDEN);
            }
        }
        return new ValidatedOutbound(scene, target, addresses, allowPrivate);
    }

    private ValidatedOutbound validatePublic(String scene, OutboundUrlNormalizer.NormalizedTarget target) {
        if (!"https".equals(target.scheme())) {
            throw new FrameworkException(OutboundReason.OUTBOUND_HTTP_FORBIDDEN);
        }
        List<InetAddress> addresses =
                OutboundIpAddressClassifier.resolveAndAssertNotBlocked(target.host());
        boolean privateHit = addresses.stream().anyMatch(address ->
                OutboundIpAddressClassifier.classify(address) == OutboundIpAddressClassifier.AddressType.PRIVATE);
        if (privateHit) {
            throw new FrameworkException(OutboundReason.OUTBOUND_PRIVATE_FORBIDDEN);
        }
        return new ValidatedOutbound(scene, target, addresses, false);
    }
}

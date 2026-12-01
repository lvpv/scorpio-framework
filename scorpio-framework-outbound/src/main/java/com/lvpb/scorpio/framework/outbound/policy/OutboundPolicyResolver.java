package com.lvpb.scorpio.framework.outbound.policy;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import com.lvpb.scorpio.framework.outbound.security.OutboundIpAddressClassifier;
import org.jspecify.annotations.Nullable;

import java.net.InetAddress;
import java.util.List;

/**
 * 出站白名单匹配器（29 号 Q1/Q3/Q5——快照只读消费的运行时裁决器）。
 *
 * <p><b>裁决序</b>：场景控制（Q1 档位——场景未启用=免管放行）→ 白名单行匹配
 * （scene+protocol+host+port 范围；启用控制且零命中即拒）→ 私网三条件 →
 * DNS 全量解析与 BLOCKED 硬拒。</p>
 *
 * <p><b>红线双层兑现</b>：TENANT 规则 allowPrivate 在快照加载期即拒（数据侧）；
 * 运行期再按行语义判私网放行条件（场景能力+PLATFORM 规则+行 allowPrivate）。</p>
 *
 * @author lvpb
 */
public class OutboundPolicyResolver {

    private final OutboundWhitelistSnapshot snapshot;
    private final com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties properties;
    private final com.lvpb.scorpio.framework.outbound.scene.OutboundSceneRegistry sceneRegistry;

    /**
     * 构造注入。
     *
     * @param snapshot      白名单快照（三通道）
     * @param properties    配置面（全局缺省档）
     * @param sceneRegistry 场景注册表
     */
    public OutboundPolicyResolver(OutboundWhitelistSnapshot snapshot,
                                  com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties properties,
                                  com.lvpb.scorpio.framework.outbound.scene.OutboundSceneRegistry sceneRegistry) {
        this.snapshot = snapshot;
        this.properties = properties;
        this.sceneRegistry = sceneRegistry;
    }

    /**
     * 校验出站目标（场景档位→白名单匹配→私网条件→DNS 分类——全通过返回放行上下文）。
     *
     * @param scene  出站场景（注册表内——上游已断言）
     * @param target 规范化目标
     * @param tenantId 当前租户（TENANT 规则匹配维度；null=平台级调用）
     * @return 放行上下文（含解析地址与私网态——客户端直连复用免二次解析）
     * @throws BusinessException 各拒绝码（URL/白名单/BLOCKED/私网/明文）
     */
    public ValidatedOutbound validate(String scene, OutboundUrlNormalizer.NormalizedTarget target,
                                     @Nullable Long tenantId) {
        // ① 场景档位（Q1：场景级控制 > 全局缺省；未启用白名单控制=免管——SSRF 硬防线仍全量在后）
        if (!sceneWhitelistEnabled(scene)) {
            return validateSsrfOnly(scene, target);
        }
        // ② 白名单行匹配（启用控制——零命中即拒）
        List<OutboundWhitelistRule> matched =
                snapshot.match(scene, target.scheme(), target.host(), target.port());
        if (matched.isEmpty()) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
        boolean allowPrivate = matched.stream()
                .filter(rule -> OutboundWhitelistRule.SCOPE_PLATFORM.equals(rule.scopeType())
                        || (ObjectUtil.isNotNull(tenantId) && rule.tenantId().equals(tenantId)))
                .anyMatch(OutboundWhitelistRule::allowPrivate);
        // ③ DNS 全量解析 + BLOCKED 硬拒（Q5——任一 BLOCKED 即拒防多 IP 迷惑）
        List<InetAddress> addresses =
                OutboundIpAddressClassifier.resolveAndAssertNotBlocked(target.host());
        // ④ 私网三条件（场景能力 + PLATFORM 规则 + 行 allowPrivate——运行期终判）
        for (InetAddress address : addresses) {
            if (OutboundIpAddressClassifier.classify(address)
                    == OutboundIpAddressClassifier.AddressType.PRIVATE
                    && !allowPrivate) {
                throw new BusinessException(CoreExceptionCode.FORBIDDEN);
            }
        }
        return new ValidatedOutbound(scene, target, addresses, allowPrivate);
    }

    /**
     * 免管档的 SSRF 硬防线校验（Q1——WHITELIST_OFF 场景仍有防线非裸奔）。
     */
    private ValidatedOutbound validateSsrfOnly(String scene, OutboundUrlNormalizer.NormalizedTarget target) {
        List<InetAddress> addresses =
                OutboundIpAddressClassifier.resolveAndAssertNotBlocked(target.host());
        boolean hasPrivate = addresses.stream().anyMatch(address ->
                OutboundIpAddressClassifier.classify(address) == OutboundIpAddressClassifier.AddressType.PRIVATE);
        // 免管档私网一律拒（无白名单行=无放行依据——Q1 缺省档语义：免管公网，不管私网）
        if (hasPrivate) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
        return new ValidatedOutbound(scene, target, addresses, false);
    }

    /**
     * 场景白名单控制开关（Q1 生效优先级：场景级行 > 全局缺省档）。
     */
    private boolean sceneWhitelistEnabled(String scene) {
        return snapshot.sceneWhitelistEnabled(scene, properties.getSceneDefaultPolicyMode());
    }
}

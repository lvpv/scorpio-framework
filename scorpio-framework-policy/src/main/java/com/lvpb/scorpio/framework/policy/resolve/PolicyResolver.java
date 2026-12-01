package com.lvpb.scorpio.framework.policy.resolve;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.policy.config.ScorpioPolicyProperties;
import com.lvpb.scorpio.framework.policy.constant.PolicyConstants;
import com.lvpb.scorpio.framework.policy.model.PolicyOverride;
import com.lvpb.scorpio.framework.policy.model.PolicyState;
import com.lvpb.scorpio.framework.policy.model.ResolvedPolicy;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.AntPathMatcher;

import java.util.List;

/**
 * 策略解析器（26 号 Q3——核心解析：默认值 → Ant 匹配 → 字段级 INHERIT 合并 → 溯源）
 *
 * <p><b>匹配策略</b>（Q4——简化，不建 forge O(段²) 打分坑⑭）：单趟 O(n) 四档
 * 确定性排序——精确路径+精确方法 &gt; 精确路径+ALL &gt; 通配路径+精确方法 &gt;
 * 通配路径+ALL（同档按 Store 返回序首行胜）。方法匹配特判 {@code ALL}
 * （修 forge 坑①——字面 equalsIgnoreCase 的 "ALL" 永不匹配）；档位排序消除
 * "同路径多行时结果随 Store 返回序漂移"的隐性歧义（实现期评审修正）。</p>
 *
 * <p><b>字段级 INHERIT 合并</b>（Q2——修 forge 缓存策略"改一个 TTL 全填 8 字段"
 * 坑）：覆盖行存在但某维度 INHERIT → 该维度走默认（DataAuditPolicyService
 * 三段式合并样板——forge 唯一做对的域）。</p>
 *
 * <p><b>溯源</b>（LoginCaptchaPolicy 可解释性精华）：每维度携带
 * DEFAULT/OVERRIDE 来源——管理端可回答"这个接口为什么匿名"。</p>
 *
 * <p><b>QPS 语义</b>（Q5——表值优先于注解）：QPS 仅随覆盖行生效（rateLimit=ENABLE
 * 行携带的值）；维度走默认时 QPS 为 null——protection 消费方回落自有注解默认。
 * 桶键不含 QPS（forge 坑⑨——改 QPS 即重置桶免疫）。</p>
 *
 * @author lvpb
 */
public class PolicyResolver {

    /**
     * Ant 匹配器（无状态线程安全——Filter 热路径单例复用，不逐请求构造）
     */
    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    /**
     * 档位：精确路径 + 精确方法（最高优先）
     */
    private static final int RANK_EXACT_PATH_EXACT_METHOD = 0;

    /**
     * 档位：精确路径 + ALL
     */
    private static final int RANK_EXACT_PATH_ALL = 1;

    /**
     * 档位：通配路径 + 精确方法
     */
    private static final int RANK_WILDCARD_EXACT_METHOD = 2;

    /**
     * 档位：通配路径 + ALL
     */
    private static final int RANK_WILDCARD_ALL = 3;

    /**
     * 不匹配哨兵档位
     */
    private static final int RANK_NO_MATCH = Integer.MAX_VALUE;

    private final ScorpioPolicyProperties properties;

    /**
     * 构造注入。
     *
     * @param properties 配置面（五维度默认值）
     */
    public PolicyResolver(@NonNull ScorpioPolicyProperties properties) {
        this.properties = properties;
    }

    /**
     * 解析策略（Filter 调用——一次请求一次）。
     *
     * @param normalizedUri 归一化 URI（contextPath 已剥——Filter 责任）
     * @param method        HTTP 方法（大写）
     * @param overrides     全量覆盖行集（快照持有——无 DB=空集全默认）
     * @return 解析结果（含溯源）
     */
    public ResolvedPolicy resolve(String normalizedUri, String method,
                                  List<PolicyOverride> overrides) {
        PolicyOverride matched = findBestMatch(normalizedUri, method, overrides);
        if (ObjectUtil.isNull(matched)) {
            return defaultPolicy(normalizedUri);
        }
        return mergePolicy(normalizedUri, matched);
    }

    private @Nullable PolicyOverride findBestMatch(String uri, String method,
                                                   List<PolicyOverride> overrides) {
        PolicyOverride best = null;
        int bestRank = RANK_NO_MATCH;
        for (PolicyOverride override : overrides) {
            if (ObjectUtil.isNull(override)) {
                // 防御 Store 返回集含 null 元素（fail-safe 跳过——启动校验外的兜底）
                continue;
            }
            int rank = rankOf(override, uri, method);
            if (rank < bestRank) {
                best = override;
                bestRank = rank;
                if (rank == RANK_EXACT_PATH_EXACT_METHOD) {
                    // 最高档无出其右——提前收束
                    break;
                }
            }
        }
        return best;
    }

    private int rankOf(PolicyOverride override, String uri, String method) {
        if (!methodMatches(override.method(), method)) {
            return RANK_NO_MATCH;
        }
        boolean exactPath = uri.equals(override.path());
        if (!exactPath && !MATCHER.match(override.path(), uri)) {
            return RANK_NO_MATCH;
        }
        boolean exactMethod = !isAllMethod(override.method());
        if (exactPath) {
            return exactMethod ? RANK_EXACT_PATH_EXACT_METHOD : RANK_EXACT_PATH_ALL;
        }
        return exactMethod ? RANK_WILDCARD_EXACT_METHOD : RANK_WILDCARD_ALL;
    }

    private boolean isAllMethod(@Nullable String overrideMethod) {
        if (StrUtil.isBlank(overrideMethod)) {
            return true;
        }
        // StrUtil 静态形态：null 安全契约内建（equals 接收者形式会触发 IDEA 可空性告警）
        return StrUtil.equalsIgnoreCase(PolicyConstants.METHOD_ALL, overrideMethod);
    }

    private boolean methodMatches(@Nullable String overrideMethod, String requestMethod) {
        return isAllMethod(overrideMethod) || overrideMethod.equalsIgnoreCase(requestMethod);
    }

    private ResolvedPolicy defaultPolicy(String normalizedUri) {
        ScorpioPolicyProperties.Defaults defaults = properties.getDefaults();
        return new ResolvedPolicy(
                defaults.isAuth(), defaults.isTenant(), defaults.isRateLimit(),
                defaults.isEncrypt(), defaults.isLog(),
                null, null,
                ResolvedPolicy.DimensionSource.DEFAULT,
                ResolvedPolicy.DimensionSource.DEFAULT,
                ResolvedPolicy.DimensionSource.DEFAULT,
                null, normalizedUri);
    }

    private ResolvedPolicy mergePolicy(String normalizedUri, PolicyOverride matched) {
        ScorpioPolicyProperties.Defaults defaults = properties.getDefaults();
        boolean auth = resolveDimension(matched.auth(), defaults.isAuth());
        boolean tenant = resolveDimension(matched.tenant(), defaults.isTenant());
        boolean rateLimit = resolveDimension(matched.rateLimit(), defaults.isRateLimit());
        // QPS 仅随覆盖行来源生效：rateLimit=ENABLE 的行携带 QPS；INHERIT 走默认时
        // 置 null——protection 消费方回落自有默认（Q5 表值优先、坑⑨桶键不含 QPS）
        Integer qps = matched.rateLimit() == PolicyState.ENABLE ? matched.rateLimitQps() : null;
        Integer burst = matched.rateLimit() == PolicyState.ENABLE ? matched.rateLimitBurst() : null;
        return new ResolvedPolicy(
                auth, tenant, rateLimit,
                resolveDimension(matched.encrypt(), defaults.isEncrypt()),
                resolveDimension(matched.log(), defaults.isLog()),
                qps, burst,
                source(matched.auth()),
                source(matched.tenant()),
                source(matched.rateLimit()),
                matched.path(), normalizedUri);
    }

    private boolean resolveDimension(PolicyState state, boolean defaultEnabled) {
        return switch (state) {
            case INHERIT -> defaultEnabled;
            case ENABLE -> true;
            case DISABLE -> false;
        };
    }

    private ResolvedPolicy.DimensionSource source(PolicyState state) {
        return state == PolicyState.INHERIT
                ? ResolvedPolicy.DimensionSource.DEFAULT
                : ResolvedPolicy.DimensionSource.OVERRIDE;
    }
}

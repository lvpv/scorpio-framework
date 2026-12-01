package com.lvpb.scorpio.framework.auth.filter;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.resolver.UnifiedTokenResolver;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.util.List;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.resolver.NativeTokenResolver;

/**
 * 身份写入过滤器（17 号规格——order +12：traceId(10)→IP(11)→身份(12)→租户(15)）
 *
 * <p>解析 token → 复合 loginId → 身份五元组写入（ExecutionIdentity + TenantContext）。
 * UnifiedTokenResolver bean 收集分流（原生分支 auth 内置 / oauth 分支扩展位）。</p>
 *
 * @author lvpb
 */
public class ExecuteIdentityFilter implements Filter {

    /**
     * token 请求头名（12 号命名基线）
     */
    public static final String TOKEN_HEADER = "scorpio-token";

    private final List<UnifiedTokenResolver> resolvers;

    /**
     * 构造注入（身份写入语境过滤——2026-11-01 实测修复）。
     *
     * <p><b>NativeTokenResolver 排除原理</b>：原生兜底分支 supports 恒真（统一校验
     * 入口语义），在身份写入语境消费会造成语义错配——无效/过期用户 token（浏览器
     * 旧 cookie）进入分流循环后其 resolve 内 checkLogin 抛 NotLoginException，
     * 阻断请求链落 Filter 500。主会话身份已由 isLogin() 主分支处理，原生兜底
     * 在本 Filter 属纯冗余；拦截层（SaInterceptor）的校验语境保留其消费。</p>
     *
     * @param resolvers 解析器列表（容器收集）
     */
    public ExecuteIdentityFilter(@NonNull List<UnifiedTokenResolver> resolvers) {
        this.resolvers = resolvers.stream()
                .filter(r -> !(r instanceof NativeTokenResolver))
                .toList();
    }

    /**
     * token 解析与身份写入（双通道：主会话链 + 统一分流链）。
     *
     * @param request  请求
     * @param response 响应
     * @param chain    过滤器链
     */
    @Override
    public void doFilter(@NonNull ServletRequest request, @NonNull ServletResponse response,
                         @NonNull FilterChain chain) throws IOException, ServletException {
        try {
            // 主会话链：已登录 → 复合 id 身份写入（复合 loginId 解析）
            if (StpUtil.isLogin()) {
                writeIdentity();
                chain.doFilter(request, response);
                return;
            }
            // 统一分流链（17 号 Q-A13 半成品补全——2026-11-01 实测）：主会话未登录但
            // 携带分流凭证（如 AK- 前缀机器身份）→ resolver 校验通过后写入机器/委托身份
            String tokenValue = StpUtil.getTokenValueNotCut();
            if (StrUtil.isNotBlank(tokenValue)) {
                for (UnifiedTokenResolver resolver : resolvers) {
                    if (resolver.supports(tokenValue)) {
                        String loginId = resolver.resolve(tokenValue);
                        writeResolverIdentity(loginId);
                        chain.doFilter(request, response);
                        return;
                    }
                }
            }
            // 未登录：继续链（拦截层负责登录检查）
            chain.doFilter(request, response);
        } finally {
            ExecutionIdentityContext.clear();
            TenantContext.clear();
            UserContext.clear();
        }
    }

    /**
     * 分流身份写入（机器/委托形态——UserContext 桥：请求期零查库）。
     *
     * @param loginId resolver 解析出的登录标识（USER 委托=复合 id / SERVICE=服务账号标识）
     */
    private void writeResolverIdentity(String loginId) {
        Long userId = CompositeLoginId.parseUserIdSafely(loginId);
        Long tenantId = ObjectUtil.isNotNull(userId) ? parseTenantIdSafe(loginId) : null;
        // 委托型（复合 id 格式）→ USER 五元组 + 复合身份双写；
        // 服务型（非复合格式）→ SERVICE 五元组（actorUserId 置空，标识见 identity 链）
        ExecutionIdentity identity = ExecutionIdentity.builder()
                .actorType(ObjectUtil.isNotNull(userId)
                        ? com.lvpb.scorpio.framework.core.context.ActorType.USER
                        : com.lvpb.scorpio.framework.core.context.ActorType.SERVICE)
                .actorUserId(userId)
                .build();
        ExecutionIdentityContext.set(identity);
        UserContext.set(UserInfo.builder()
                .userId(userId)
                .tenantId(tenantId)
                .username(readSessionUsername())
                .build());
        if (ObjectUtil.isNotNull(tenantId)) {
            TenantContext.setTenantId(tenantId);
        }
    }

    /**
     * 写入身份五元组 + UserContext 桥（身份双写——2026-10-31 example-auth 实测
     * 缺口回填：复合 loginId 解析 userId/tenantId 后同步写 UserContext，
     * 业务经 UserContext.getUserId()/getTenantId() 零查库读取）。
     */
    private void writeIdentity() {
        String loginId = String.valueOf(StpUtil.getLoginId());
        Long userId = CompositeLoginId.parseUserIdSafely(loginId);
        Long tenantId = parseTenantIdSafe(loginId);
        if (ObjectUtil.isNotNull(userId)) {
            ExecutionIdentity identity = ExecutionIdentity.builder()
                    .actorType(com.lvpb.scorpio.framework.core.context.ActorType.USER)
                    .actorUserId(userId)
                    .build();
            ExecutionIdentityContext.set(identity);
            if (ObjectUtil.isNotNull(tenantId)) {
                TenantContext.setTenantId(tenantId);
            }
            // 身份双写第二写：UserContext 桥（请求期零查库——17 号 Q-A04②）
            // F37：username 从 TokenSession 读（登录链 preloadSession 写入）——
            // 修操作审计 username 恒 null：UserContext 此前只有 id 两元组
            UserContext.set(UserInfo.builder()
                    .userId(userId)
                    .tenantId(tenantId)
                    .username(readSessionUsername())
                    .build());
        }
    }

    /**
     * 读 TokenSession 的 username（登录链 preloadSession 写入；F37）。
     *
     * <p>会话未携带（历史会话/匿名）返回 null——不查库（17 号 Q-A04② 零查库红线）。</p>
     *
     * @return 登录名；无则 null
     */
    private String readSessionUsername() {
        try {
            Object username = StpUtil.getTokenSession().get("username");
            return ObjectUtil.isNull(username) ? null : String.valueOf(username);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 安全解析 tenantId。
     *
     * @param loginId 复合 loginId
     * @return tenantId；格式异常返回 null
     */
    private Long parseTenantIdSafe(String loginId) {
        try {
            return CompositeLoginId.parseTenantId(loginId);
        } catch (Exception e) {
            return null;
        }
    }
}

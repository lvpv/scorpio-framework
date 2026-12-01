package com.lvpb.scorpio.framework.sso.config;

import cn.hutool.core.util.ObjectUtil;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.sso.processor.SaSsoClientProcessor;
import cn.dev33.satoken.sso.strategy.SaSsoClientStrategy;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import lombok.extern.slf4j.Slf4j;

/**
 * SSO Client Strategy 配置器（21 号 v1.1——ticketResultHandle 桥接管 Client 登录）
 *
 * <p><b>缺口背景</b>（1.46 源码实证）：官方 {@code _loginByTicket} 直调
 * {@code stpLogic.login(ctr.loginId, ...)}——绕过 scorpio 会话协议：
 * TokenSession 不预载身份（userId/tenantId 请求期零查库失效）。
 * {@code strategy.ticketResultHandle != null} 时<b>完全接管</b>登录环节
 * （源码 return 短路）——正是 scorpio 桥的切入缝隙。</p>
 *
 * <p><b>scorpio 接管姿势</b>：</p>
 * <ul>
 *   <li><b>ticketResultHandle</b> → 复刻官方登录参数（余下 token 时长 + 设备 id
 *       ——会话租期与认证中心同步）+ <b>Session 预载</b>（复合 id 解析
 *       userId/tenantId 写 TokenSession——与 AuthFacade.preloadSession 同协议）+
 *       租户上下文对齐 + redirect 回业务地址；</li>
 *   <li><b>convertCenterIdToLoginId / convertLoginIdToCenterId</b> → 保持官方
 *       透传默认——<b>体系内零配置互通</b>（Server/Client 同为 scorpio 应用时
 *       centerId 即复合串 {@code 1-1001}，解析成功自动预载）；跨体系接入时业务
 *       覆写此回调做 centerId → 本地复合 id 映射（公开字段，@PostConstruct 覆写，
 *       非复合格式则 Session 预载降级跳过——业务自行管理身份装载）。</li>
 * </ul>
 *
 * <p><b>审计说明</b>：StpUtil.login 触发官方 SaTokenListener 全局链——
 * scorpio AuthTokenListenerBridge 自动收到登录事件（官方通道，无需重复桥）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class SaSsoClientStrategyConfigurer {

    /**
     * 配置 ticketResultHandle（装配期调用——本类由 AutoConfiguration 创建后立即执行）。
     */
    public SaSsoClientStrategyConfigurer() {
        SaSsoClientStrategy strategy = SaSsoClientProcessor.instance.ssoClientTemplate.strategy;

        // ticketResultHandle：票据校验通过后接管登录——scorpio 会话协议（复合 id + Session 预载）
        strategy.ticketResultHandle = (ctr, back) -> {
            String loginId = String.valueOf(ctr.loginId);
            // 登录（对齐官方参数）
            StpUtil.login(ctr.loginId, new SaLoginParameter()
                    .setTimeout(ctr.remainTokenTimeout)
                    .setDeviceId(ctr.deviceId));
            // Session 预载（scorpio 协议）：复合 id 解析身份写 TokenSession——请求期零查库
            Long userId = CompositeLoginId.parseUserIdSafely(loginId);
            if (ObjectUtil.isNotNull(userId)) {
                // 复合格式已验证——parseTenantId 安全（格式非法已在上方短路）
                Long tenantId = CompositeLoginId.parseTenantId(loginId);
                var tokenSession = StpUtil.getTokenSession();
                tokenSession.set("userId", userId);
                tokenSession.set("tenantId", tenantId);
                TenantContext.setTenantId(tenantId);
                log.info("[scorpio] sso client 票据登录成功: userId={}, tenantId={}", userId, tenantId);
            } else {
                log.warn("[scorpio] sso client 票据登录 loginId 非复合格式，Session 预载降级跳过");
            }
            // 重定向回业务地址（对齐官方默认行为）
            return SaHolder.getResponse().redirect(back);
        };
    }
}

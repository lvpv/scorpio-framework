package com.lvpb.scorpio.framework.sso.config;

import cn.hutool.core.util.ObjectUtil;
import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.strategy.SaSsoServerStrategy;
import cn.dev33.satoken.util.SaResult;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.facade.LoginCommand;
import com.lvpb.scorpio.framework.auth.facade.LoginResult;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;

/**
 * SSO Server Strategy 双回调配置器（21 号规格二.3——授权地址可运行前提）
 *
 * <p><b>官方契约</b>（server 文档 + 1.46 源码实证）：{@code /sso/auth} 未登录时走
 * {@code strategy.notLoginView}；{@code /sso/doLogin}（RestAPI 登录）走
 * {@code strategy.doLoginHandle}——不配置则空实现（登录恒失败）。访问链：
 * {@code SaSsoServerProcessor.instance.ssoServerTemplate.strategy}
 * （public 字段，1.46 无 instance 直达——与 oauth 的 SaOAuth2Strategy.instance 差异）。</p>
 *
 * <p><b>scorpio 桥接</b>：</p>
 * <ul>
 *   <li><b>doLoginHandle</b> → 桥 {@link AuthFacade}（与 NATIVE/OAuth 登录同引擎：
 *       BCrypt 校验 + 复合 loginId + Session 预载 + 多端互斥 + 事件审计——
 *       三层登录统一，06 号四层设计裁决）；</li>
 *   <li><b>notLoginView</b> → 前后端分离默认 JSON（401 语义 + 引导登录——
 *       官方默认无视图实现，前后端分离基线必须 JSON 化）。</li>
 * </ul>
 *
 * <p><b>业务覆写通道</b>：Strategy 是公开字段——业务 @PostConstruct 晚于本配置器
 * 执行即可整体替换任一回调（如自定义 H5 登录页）。</p>
 *
 * <p><b>SSO 无 confirmView</b>（与 OAuth 差异——授权即确认，无 scope 授权页，
 * 21 号规格二.3 差异记录）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class SaSsoServerStrategyConfigurer {

    /**
     * 配置双回调（装配期调用——本类由 AutoConfiguration 创建后立即执行）。
     *
     * @param authFacadeProvider 门面 Provider（可空——纯 sso 无 auth 登录引擎时
     *                           doLoginHandle 降级为错误提示，业务自行覆写）
     */
    public SaSsoServerStrategyConfigurer(@NonNull ObjectProvider<AuthFacade> authFacadeProvider) {
        AuthFacade authFacade = authFacadeProvider.getIfAvailable();
        SaSsoServerStrategy strategy = SaSsoServerProcessor.instance.ssoServerTemplate.strategy;

        // ① doLoginHandle：/sso/doLogin RestAPI 登录 → 桥 auth 登录门面（同引擎）
        strategy.doLoginHandle = (name, pwd) -> {
            if (ObjectUtil.isNull(authFacade)) {
                return SaResult.error("未集成 auth 登录引擎——业务请覆写 SaSsoServerStrategy.doLoginHandle");
            }
            try {
                // 组件 SaRequest 无 getClientIP API（同 oauth 实证）——从请求头保守取值
                String ip = cn.hutool.core.util.StrUtil.emptyIfNull(cn.hutool.core.util.StrUtil.blankToDefault(
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("X-Forwarded-For"),
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("RemoteAddr")));
                String userAgent = cn.hutool.core.util.StrUtil.emptyIfNull(
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("User-Agent"));
                LoginResult result = authFacade.login(new LoginCommand(
                        AuthConstants.GRANT_TYPE_PASSWORD, name, pwd, null, null, null, null,
                        null, ClientType.ADMIN_WEB, ip, userAgent));
                log.info("[scorpio] sso doLoginHandle 登录成功: userId={}", result.userId());
                return SaResult.ok("登录成功");
            } catch (Exception ex) {
                log.warn("[scorpio] sso doLoginHandle 登录失败: {}", ex.getMessage());
                return SaResult.error(ex.getMessage());
            }
        };

        // ② notLoginView：前后端分离默认 JSON（业务可覆写为 H5 登录页）
        strategy.notLoginView = () -> JsonUtils.toJson(
                ActionResult.error(CoreExceptionCode.UNAUTHORIZED));
    }
}

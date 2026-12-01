package com.lvpb.scorpio.framework.oauth.config;

import cn.hutool.core.util.ObjectUtil;
import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.dev33.satoken.oauth2.processor.SaOAuth2ServerProcessor;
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
 * sa-token OAuth2 Strategy 三回调配置器（18 号 v1.1 P0-2——授权码模式可运行前提）
 *
 * <p><b>官方契约</b>（server 搭建文档）：授权码/隐式模式依赖三个策略回调——
 * 不配置则走"仅测试用"默认实现（doLoginHandle 假登录）。本配置器按 scorpio
 * 约定桥接：</p>
 * <ul>
 *   <li><b>doLoginHandle</b> → 桥 {@link AuthFacade}（与 NATIVE 登录同协议：
 *       BCrypt 校验 + 复合 loginId + Session 预载 + 多端互斥 + 事件审计——
 *       授权码模式的浏览器登录与 REST 登录走同一套引擎语义）；</li>
 *   <li><b>notLoginView</b> → 前后端分离默认 JSON（401 语义 + 引导登录——
 *       官方默认 HTML 表单不适合前后端分离基线）；</li>
 *   <li><b>confirmView</b> → 前后端分离默认 JSON（引导前端渲染授权确认页，
 *       确认动作 POST /oauth2/doConfirm 完成授权）。</li>
 * </ul>
 *
 * <p><b>业务覆写通道</b>：{@code SaOAuth2Strategy.instance} 是公开静态策略——
 * 业务 @PostConstruct 晚于本配置器执行即可整体替换任一回调（如自定义 H5 登录页）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class SaOAuth2StrategyConfigurer {

    /**
     * 配置三回调（装配期调用——本类由 AutoConfiguration 创建后立即执行）。
     *
     * @param authFacadeProvider 门面 Provider（可空——纯 oauth 无 auth 登录引擎时
     *                           doLoginHandle 降级为 401 提示，业务自行覆写）
     */
    public SaOAuth2StrategyConfigurer(@NonNull ObjectProvider<AuthFacade> authFacadeProvider) {
        AuthFacade authFacade = authFacadeProvider.getIfAvailable();

        // ① doLoginHandle：授权码模式浏览器登录 → 桥 auth 登录门面（同协议）
        SaOAuth2Strategy.instance.doLoginHandle = (name, pwd) -> {
            if (ObjectUtil.isNull(authFacade)) {
                return SaResult.error("未集成 auth 登录引擎——业务请覆写 SaOAuth2Strategy.instance.doLoginHandle");
            }
            try {
                // 组件 SaRequest 无 getClientIP API（javap 实证）——从 XFF/RemoteAddr 头保守取值
                String ip = cn.hutool.core.util.StrUtil.emptyIfNull(cn.hutool.core.util.StrUtil.blankToDefault(
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("X-Forwarded-For"),
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("RemoteAddr")));
                String userAgent = cn.hutool.core.util.StrUtil.emptyIfNull(
                        cn.dev33.satoken.context.SaHolder.getRequest().getHeader("User-Agent"));
                LoginResult result = authFacade.login(new LoginCommand(
                        AuthConstants.GRANT_TYPE_PASSWORD, name, pwd, null, null, null, null,
                        null, ClientType.ADMIN_WEB, ip, userAgent));
                log.info("[scorpio] oauth doLoginHandle 登录成功: userId={}", result.userId());
                return SaResult.ok("登录成功");
            } catch (Exception ex) {
                log.warn("[scorpio] oauth doLoginHandle 登录失败: {}", ex.getMessage());
                return SaResult.error(ex.getMessage());
            }
        };

        // ② notLoginView：前后端分离默认 JSON（业务可覆写为 H5 登录页）
        SaOAuth2Strategy.instance.notLoginView = () -> JsonUtils.toJson(
                ActionResult.error(CoreExceptionCode.UNAUTHORIZED));

        // ③ confirmView：前后端分离默认 JSON（引导前端渲染授权确认页——
        //    纯提示体不占协议码，业务可覆写为 H5 授权页）
        SaOAuth2Strategy.instance.confirmView = (clientId, scopes) -> JsonUtils.toJson(java.util.Map.of(
                "message", "应用 " + clientId + " 请求授权，请确认",
                "scopes", scopes,
                "confirmAction", "POST /oauth2/doConfirm" ));
    }
}

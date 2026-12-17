package com.lvpb.scorpio.framework.sso.endpoint;

import cn.dev33.satoken.annotation.SaIgnore;
import cn.dev33.satoken.sso.model.SaCheckTicketResult;
import cn.dev33.satoken.sso.processor.SaSsoClientProcessor;
import cn.dev33.satoken.sso.template.SaSsoClientUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.sso.core.SsoClientTicketLogin;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * SSO Client 前后端分离 H5 门面（对齐官方 SSO-H5）。
 *
 * <p>随 {@code scorpio.sso.client.enabled} 自动装配；业务零自研 Controller。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@RestController
@RequiredArgsConstructor
public class SsoClientH5Endpoint {

    private final ObjectProvider<AuthSession> authSessionProvider;
    private final ObjectProvider<AuthProvider> authProviderProvider;

    /**
     * 当前是否已登录。
     *
     * @return 结果
     */
    @SaIgnore
    @RequestMapping("/sso/isLogin")
    public ActionResult<Map<String, Object>> isLogin() {
        Map<String, Object> data = new LinkedHashMap<>();
        boolean loggedIn = StpUtil.isLogin();
        data.put("login", loggedIn);
        if (loggedIn) {
            data.put("loginId", String.valueOf(StpUtil.getLoginId()));
        }
        return ActionResult.success(data);
    }

    /**
     * 返回单点登录授权地址。
     *
     * @param clientLoginUrl 客户端登录地址
     * @return 结果
     */
    @SaIgnore
    @RequestMapping("/sso/getSsoAuthUrl")
    public ActionResult<String> getSsoAuthUrl(
            @RequestParam(value = "clientLoginUrl", required = false) String clientLoginUrl) {
        if (!StringUtils.hasText(clientLoginUrl)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "clientLoginUrl 不能为空", null);
        }
        String serverAuthUrl = SaSsoClientUtil.buildServerAuthUrl(clientLoginUrl, "");
        return ActionResult.success(serverAuthUrl);
    }

    /**
     * 用票据完成本地登录。
     *
     * @param ticket 票据
     * @return 结果
     */
    @SaIgnore
    @RequestMapping("/sso/doLoginByTicket")
    public ActionResult<Map<String, Object>> doLoginByTicket(
            @RequestParam("ticket") String ticket) {
        if ((!StringUtils.hasText((ticket)))) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "ticket 不能为空", null);
        }
        SaCheckTicketResult ctr = SaSsoClientProcessor.instance.checkTicket(ticket);
        String token = SsoClientTicketLogin.login(
                ctr,
                authSessionProvider.getIfAvailable(),
                authProviderProvider.getIfAvailable());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tokenValue", token);
        data.put("tokenName", StpUtil.getTokenName());
        data.put("loginId", String.valueOf(ctr.loginId));
        return ActionResult.success(data);
    }
}

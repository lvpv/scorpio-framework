package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.strategy.SaSsoServerStrategy;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import lombok.extern.slf4j.Slf4j;

/**
 * SSO Server Strategy：授权页未登录视图 + RestAPI 登录钩子。
 *
 * <p>对齐 oauth：框架<strong>不</strong>验密、不编排登录路径；业务（或合一 IdP 的 OAuth）
 * 先建会话，再走 {@code /sso/auth} 发票。{@code doLoginHandle} /
 * {@code notLoginView} 均为公开字段，业务 {@code @PostConstruct} 可整体覆写。</p>
 *
 * @author lvpb
 */
@Slf4j
public class SaSsoServerStrategyConfigurer {

    public SaSsoServerStrategyConfigurer() {
        SaSsoServerStrategy strategy = SaSsoServerProcessor.instance.ssoServerTemplate.strategy;

        // /sso/doLogin：禁止在 L1 回填 AuthFacade；默认引导先完成业务登录
        strategy.doLoginHandle = (name, pwd) -> ActionResult.error(
                CoreExceptionCode.UNAUTHORIZED.code(),
                "请先完成业务登录（合一 IdP 走 OAuth /oauth2/token），再访问 /sso/auth");

        // 前后端分离默认 JSON（业务可覆写为 H5 登录页）
        strategy.notLoginView = () -> JsonUtils.toJson(
                ActionResult.error(CoreExceptionCode.UNAUTHORIZED));

        log.info("{} Server Strategy 已装配（doLoginHandle=需先登录，notLoginView=JSON）",
                SsoConstants.LOG_PREFIX);
    }
}

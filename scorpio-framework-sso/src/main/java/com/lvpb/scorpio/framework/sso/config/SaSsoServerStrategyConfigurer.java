package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.strategy.SaSsoServerStrategy;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.core.SsoNotLoginViews;
import lombok.extern.slf4j.Slf4j;

/**
 * SSO Server Strategy：授权页未登录视图 + RestAPI 登录钩子。
 *
 * <p>对齐 oauth：框架<strong>不</strong>验密、不编排登录路径；业务（或合一 IdP 的 OAuth）
 * 先建会话，再走 {@code /sso/auth} 发票。{@code doLoginHandle} /
 * {@code notLoginView} 均为公开字段，业务 {@code @PostConstruct} 可整体覆写
 * （例：IdP Cookie 形态改为 302 登录页）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class SaSsoServerStrategyConfigurer {

    /**
     * 创建实例。
     */
    public SaSsoServerStrategyConfigurer() {
        SaSsoServerStrategy strategy = SaSsoServerProcessor.instance.ssoServerTemplate.strategy;

        // /sso/doLogin：本模块不直接完成业务登录，默认引导调用方先登录。
        strategy.doLoginHandle = (name, pwd) -> ActionResult.error(
                CoreExceptionCode.UNAUTHORIZED.code(),
                "请先完成业务登录（合一 IdP 走 OAuth /oauth2/token），再访问 /sso/auth");

        // 前后端分离默认协议 JSON（带 data.ssoNotLogin；业务可覆写为 302）
        strategy.notLoginView = SsoNotLoginViews::json;

        log.info("{} Server Strategy 已装配（doLoginHandle=需先登录，notLoginView=协议 JSON）",
                SsoConstants.LOG_PREFIX);
    }
}

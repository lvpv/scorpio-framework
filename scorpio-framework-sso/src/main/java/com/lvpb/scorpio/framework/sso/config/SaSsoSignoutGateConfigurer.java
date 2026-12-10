package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.sso.config.SaSsoClientModel;
import cn.dev33.satoken.sso.message.SaSsoMessage;
import cn.dev33.satoken.sso.message.handle.SaSsoMessageHandle;
import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.template.SaSsoServerTemplate;
import cn.dev33.satoken.sso.template.SaSsoTemplate;
import cn.dev33.satoken.sso.util.SaSsoConsts;
import cn.dev33.satoken.util.SaResult;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.core.SsoClientContract;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.Ordered;

/**
 * Server {@code signout} 闸门：按接入方注册表 {@code isSlo} 决定是否废中心会话。
 *
 * <ul>
 *   <li>{@code isSlo=false}：子系统本地已注销即可，不 {@code logout(loginId)}、不广播
 *       {@code logoutCall}——管理台中心会话保持；</li>
 *   <li>{@code isSlo=true} 或未登记：走官方 {@link cn.dev33.satoken.sso.message.handle.server.SaSsoMessageSignoutHandle}。</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-11
 */
@Slf4j
public class SaSsoSignoutGateConfigurer implements SmartInitializingSingleton, Ordered {

    @Override
    public void afterSingletonsInstantiated() {
        SaSsoServerTemplate serverTemplate = SaSsoServerProcessor.instance.ssoServerTemplate;
        SaSsoMessageHandle official = serverTemplate.messageHolder.getHandle(SaSsoConsts.MESSAGE_SIGNOUT);
        serverTemplate.messageHolder.addHandle(new SaSsoMessageHandle() {
            @Override
            public String getHandlerType() {
                return SaSsoConsts.MESSAGE_SIGNOUT;
            }

            @Override
            public Object handle(SaSsoTemplate ssoTemplate, SaSsoMessage message) {
                SaSsoServerTemplate tpl = (SaSsoServerTemplate) ssoTemplate;
                String client = message.getString(tpl.paramName.client);
                if (StrUtil.isNotBlank(client)) {
                    SaSsoClientModel model = tpl.getServerConfig().getClients().get(client);
                    if (SsoClientContract.skipCenterLogout(model)) {
                        log.info("{} signout gated: client={} isSlo=false → skip center logout",
                                SsoConstants.LOG_PREFIX, client);
                        return SaResult.ok("skipped center logout (client isSlo=false)");
                    }
                }
                if (ObjectUtil.isNull(official)) {
                    return SaResult.error("signout handler missing");
                }
                return official.handle(ssoTemplate, message);
            }
        });
        log.info("{} signout 闸门已装配（按 Client.isSlo 决定是否废中心会话）", SsoConstants.LOG_PREFIX);
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}

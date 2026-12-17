package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.sso.config.SaSsoClientModel;
import cn.dev33.satoken.sso.message.SaSsoMessage;
import cn.dev33.satoken.sso.message.handle.SaSsoMessageHandle;
import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.template.SaSsoServerTemplate;
import cn.dev33.satoken.sso.template.SaSsoTemplate;
import cn.dev33.satoken.sso.util.SaSsoConsts;
import cn.dev33.satoken.util.SaResult;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.core.SsoClientContract;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.Ordered;
import org.springframework.util.StringUtils;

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

    /**
     * 全部单例就绪后做启动检查或注册。
     *
     * {@inheritDoc}
     */
    @Override
    public void afterSingletonsInstantiated() {
        SaSsoServerTemplate serverTemplate = SaSsoServerProcessor.instance.ssoServerTemplate;
        SaSsoMessageHandle official = serverTemplate.messageHolder.getHandle(SaSsoConsts.MESSAGE_SIGNOUT);
        serverTemplate.messageHolder.addHandle(new SaSsoMessageHandle() {
            /**
             * 返回处理器类型。
             *
             * {@inheritDoc}
             *
             * @return 文本
             */
            @Override
            public String getHandlerType() {
                return SaSsoConsts.MESSAGE_SIGNOUT;
            }

            /**
             * 处理这一次调用。
             *
             * {@inheritDoc}
             *
             * @param ssoTemplate 单点登录模板
             * @param message 消息
             * @return 结果
             */
            @Override
            public Object handle(SaSsoTemplate ssoTemplate, SaSsoMessage message) {
                SaSsoServerTemplate tpl = (SaSsoServerTemplate) ssoTemplate;
                String client = message.getString(tpl.paramName.client);
                if ((StringUtils.hasText((client)))) {
                    SaSsoClientModel model = tpl.getServerConfig().getClients().get(client);
                    if (SsoClientContract.skipCenterLogout(model)) {
                        log.info("{} signout gated: client={} isSlo=false → skip center logout",
                                SsoConstants.LOG_PREFIX, client);
                        return SaResult.ok("skipped center logout (client isSlo=false)");
                    }
                }
                if (Objects.isNull((official))) {
                    return SaResult.error("signout handler missing");
                }
                return official.handle(ssoTemplate, message);
            }
        });
        log.info("{} signout 闸门已装配（按 Client.isSlo 决定是否废中心会话）", SsoConstants.LOG_PREFIX);
    }

    /**
     * 返回顺序。数值越小越先执行。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}

package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.sso.message.SaSsoMessage;
import cn.dev33.satoken.sso.processor.SaSsoClientProcessor;
import cn.dev33.satoken.sso.template.SaSsoClientTemplate;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import cn.dev33.satoken.util.SaResult;
import cn.dev33.satoken.sso.exception.SaSsoException;
import cn.dev33.satoken.sso.error.SaSsoErrorCode;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.Ordered;

/**
 * Client 注销隔离：向中心 {@code pushS/signout} 后，本端仅
 * {@code logoutByTokenValue}（当前 token），避免共享 Redis + 同 tokenName 时
 * {@code logout(loginId)} 误清 IdP 中心会话。
 *
 * <p>是否废中心会话由 Server 注册表 {@code isSlo} 闸门决定（见
 * {@link SaSsoSignoutGateConfigurer}）。</p>
 *
 * @author lvpb
 * @since 2026-12-11
 */
@Slf4j
public class SaSsoClientLogoutIsolateConfigurer implements SmartInitializingSingleton, Ordered {

    @Override
    public void afterSingletonsInstantiated() {
        SaSsoClientTemplate original = SaSsoClientProcessor.instance.ssoClientTemplate;
        SaSsoClientProcessor.instance.ssoClientTemplate = new SaSsoClientTemplate() {
            @Override
            public void ssoLogout(Object loginId, SaLogoutParameter logoutParameter) {
                Object centerId = strategy.convertLoginIdToCenterId.run(loginId);
                SaSsoMessage message = buildSignoutMessage(centerId, logoutParameter);
                SaResult result = pushMessageAsSaResult(message);
                if (result.getCode() == null || SaResult.CODE_SUCCESS != result.getCode()) {
                    throw new SaSsoException(result.getMsg()).setCode(SaSsoErrorCode.CODE_30006);
                }
                // 只清本端当前 token，不动同 loginId 下中心会话（共享 Redis）
                String token = getStpLogicOrGlobal().getTokenValue();
                if (StrUtil.isNotBlank(token)) {
                    getStpLogicOrGlobal().logoutByTokenValue(token);
                } else {
                    getStpLogicOrGlobal().logout(loginId, logoutParameter);
                }
            }
        };
        // 保留已装配的 strategy（含 ticketResultHandle）
        SaSsoClientProcessor.instance.ssoClientTemplate.strategy = original.strategy;
        SaSsoClientProcessor.instance.ssoClientTemplate.paramName = original.paramName;
        log.info("{} Client 注销隔离已装配（本地 logoutByTokenValue，中心由 isSlo 闸门决定）",
                SsoConstants.LOG_PREFIX);
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}

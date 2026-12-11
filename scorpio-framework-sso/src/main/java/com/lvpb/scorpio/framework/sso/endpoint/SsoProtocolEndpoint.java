package com.lvpb.scorpio.framework.sso.endpoint;

import cn.dev33.satoken.annotation.SaIgnore;
import cn.dev33.satoken.sso.processor.SaSsoClientProcessor;
import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.util.SaSsoConsts;
import com.lvpb.scorpio.framework.sso.config.ScorpioSsoProperties;
import org.jspecify.annotations.NonNull;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SSO 协议端点（21 号规格二.2——STS 标准路径，与 oauth /oauth2/* 同性质的协议端点例外）
 *
 * <p><b>职责</b>：把 {@code /sso/*} 全部请求按角色转发给 sa-token 双协议处理器：
 * Server 四端点（auth 授权 / doLogin RestAPI 登录 / signout 单点注销 / pushS
 * 接收推送）经 {@link SaSsoServerProcessor#dister()}；Client 四端点（login /
 * logout / pushC / logoutCall）经 {@link SaSsoClientProcessor#dister()}。</p>
 *
 * <p><b>单端点分发设计</b>（v1.1 实现裁决）：双角色路径集不相交（1.46 ApiName
 * 实证：auth/doLogin/signout/pushS vs login/logout/pushC/logoutCall），但两个
 * Controller 同映射 {@code /sso/*} 在联邦形态（Server+Client 同开——多级认证
 * 中心）下触发 Spring Ambiguous mapping 启动冲突——故单端点内按开关顺序分发，
 * {@code NOT_HANDLE}（官方未路由标记）兜底移交下一角色。</p>
 *
 * <p><b>分开关语义</b>：全关时端点仍注册但恒返回 NOT_HANDLE（未启用语义）；
 * 角色组件（Strategy 桥/SPI 校验）按各自开关装配——见
 * {@code ScorpioSsoAutoConfiguration}。</p>
 *
 * <p><b>未登录</b>：本端点 {@code @SaIgnore} + auth 内置 {@code /sso/**} 白名单，
 * 避免全局 checkLogin 抢先吐 HTTP 401；未登录由 Server {@code notLoginView}
 * （默认 {@link com.lvpb.scorpio.framework.sso.core.SsoNotLoginViews}）处理。</p>
 *
 * @author lvpb
 */
@SaIgnore
@RestController
public class SsoProtocolEndpoint {

    private final ScorpioSsoProperties properties;

    /**
     * 构造注入。
     *
     * @param properties sso 配置面
     */
    public SsoProtocolEndpoint(@NonNull ScorpioSsoProperties properties) {
        this.properties = properties;
    }

    /**
     * SSO 协议统一入口（Server: auth/doLogin/signout/pushS；Client: login/logout/pushC/logoutCall）。
     *
     * @return 协议处理器分发结果（重定向 / JSON / SaResult）
     */
    @RequestMapping("/sso/*")
    public Object dispatch() {
        // Server 优先（认证中心是联邦形态的主角色）
        if (properties.getServer().isEnabled()) {
            Object result = SaSsoServerProcessor.instance.dister();
            if (!SaSsoConsts.NOT_HANDLE.equals(result)) {
                return result;
            }
        }
        // Client 兜底（路径不属于 Server 端点集时移交——联邦同开场景）
        if (properties.getClient().isEnabled()) {
            return SaSsoClientProcessor.instance.dister();
        }
        return SaSsoConsts.NOT_HANDLE;
    }
}

package com.lvpb.scorpio.framework.oauth.endpoint;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.oauth2.processor.SaOAuth2ServerProcessor;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.oauth.exception.OAuthReason;
import org.jspecify.annotations.NonNull;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * OAuth2 协议端点（RFC 标准路径——17 号"零端点纪律"的唯一例外，18 号 v1.1 落地）
 *
 * <p><b>职责</b>：把 {@code /oauth2/*} 全部请求转发给 sa-token 的协议处理器
 * {@link SaOAuth2ServerProcessor#dister()}——授权码 / token / doConfirm / doLogin /
 * doLogout / revoke 等全部 RFC 端点经此单口分发（官方集成标准姿势）。</p>
 *
 * <p><b>装配形态</b>：由 ScorpioOauthAutoConfiguration @Bean 注册（随
 * scorpio.oauth.enabled 启停）——业务项目零编码即获得完整 OAuth2-Server 协议面
 * （2026-11-01 装配缺口修复：此前端点类存在但无任何注册点，协议面实际不生效）。</p>
 *
 * <p><b>纳管态精确拦截</b>（06 号互斥修正 v2——运行时拦截替代启动硬报错）：
 * {@code scorpio.sso.client.enabled=true}（本应用被上游认证中心纳管）时，
 * authorization_code 流程发起端点 {@code /oauth2/authorize} 被拦截——浏览器
 * 登录环节与上游 SSO 真冲突（本地密码门面禁用）；password/sms_code/
 * client_credentials 等 API 式 grant 不经此端点，纳管态合法可用。
 * 跨模块读 Environment 属性（oauth 与 sso 平级互不依赖）。</p>
 *
 * <p><b>前提配套</b>：Strategy 三回调（doLoginHandle/notLoginView/confirmView）
 * 由 {@code SaOAuth2StrategyConfigurer} 桥接配置——否则授权码模式走官方
 * "仅测试用"默认实现（18 号 v1.1 实测对照缺口）。</p>
 *
 * @author lvpb
 */
@RestController
public class OAuth2ProtocolEndpoint {

    /**
     * 纳管态标记（构造期解析——请求期零开销）
     */
    private final boolean ssoManaged;

    /**
     * 构造注入。
     *
     * @param environment 环境属性（读 scorpio.sso.client.enabled——跨模块零类依赖）
     */
    public OAuth2ProtocolEndpoint(@NonNull Environment environment) {
        this.ssoManaged = Boolean.parseBoolean(
                environment.getProperty("scorpio.sso.client.enabled", "false"));
    }

    /**
     * OAuth2 协议统一入口（authorize/token/doConfirm/doLogin/doLogout/revoke...）。
     *
     * @return 协议处理器分发结果（视图重定向 / JSON / SaResult）
     */
    /**
     * 仅挂载 Sa-Token 内置协议路径；{@code /oauth2/userinfo} 由
     * {@link OAuth2UserinfoEndpoint} 单独提供（1.46 无内置，避免被本分发打成 not handle）。
     */
    @RequestMapping({
            "/oauth2/authorize",
            "/oauth2/token",
            "/oauth2/refresh",
            "/oauth2/revoke",
            "/oauth2/client_token",
            "/oauth2/doLogin",
            "/oauth2/doConfirm"
    })
    public Object dispatch() {
        String path = SaHolder.getRequest().getRequestPath();
        // 纳管态授权码模式拦截（v2 精确拦截——官方常量匹配：业务覆写 Api.authorize
        // 路径后本判定依然正确——contains 硬编码不可维护）
        if (ssoManaged && StrUtil.isNotBlank(path)
                && path.endsWith(cn.dev33.satoken.oauth2.consts.SaOAuth2Consts.Api.authorize)) {
            throw new FrameworkException(OAuthReason.SSO_MANAGED_GRANT_BLOCKED);
        }
        Object result = SaOAuth2ServerProcessor.instance.dister();
        // RestController 默认把 String 当 text/plain；登录/确认页需按 HTML 输出
        if (result instanceof String html && StrUtil.startWithIgnoreCase(html.trim(), "<!DOCTYPE html")) {
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(html);
        }
        return result;
    }
}

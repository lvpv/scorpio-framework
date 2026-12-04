package com.lvpb.scorpio.framework.oauth.endpoint;

import cn.dev33.satoken.oauth2.processor.SaOAuth2ServerProcessor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * OAuth2 协议分发（官方
 * <a href="https://sa-token.com/oauth2/oauth2-server.html">oauth2-server</a>）。
 *
 * <p>{@code /oauth2/*} → {@link SaOAuth2ServerProcessor#dister()}；
 * {@code getRedirectUri} 由 {@link OAuth2ServerH5Endpoint} 单独提供。</p>
 *
 * @author lvpb
 * @since 2026-12-05
 */
@RestController
public class OAuth2ProtocolEndpoint {

    @RequestMapping("/oauth2/*")
    public Object dispatch() {
        return SaOAuth2ServerProcessor.instance.dister();
    }
}

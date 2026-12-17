package com.lvpb.scorpio.framework.oauth.endpoint;

import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.oidc.OidcDiscoveryService;
import com.lvpb.scorpio.framework.oauth.oidc.OidcKeyService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * OIDC Discovery + JWKS。
 *
 * @author lvpb
 * @since 2026-12-10
 */
@RestController
public class OidcDiscoveryEndpoint {

    private final OidcDiscoveryService discoveryService;
    private final OidcKeyService keyService;

    /**
     * 创建实例。
     *
     * @param discoveryService 发现服务
     * @param keyService 键服务
     */
    public OidcDiscoveryEndpoint(OidcDiscoveryService discoveryService, OidcKeyService keyService) {
        this.discoveryService = discoveryService;
        this.keyService = keyService;
    }

    /**
     * 返回 OIDC 发现文档。
     *
     * @return 键值结果
     */
    @GetMapping(OauthConstants.Path.DISCOVERY)
    public Map<String, Object> discovery() {
        return discoveryService.document();
    }

    /**
     * 返回验签公钥集合。
     *
     * @return 键值结果
     */
    @GetMapping(OauthConstants.Path.JWKS)
    public Map<String, Object> jwks() {
        return keyService.jwks();
    }
}

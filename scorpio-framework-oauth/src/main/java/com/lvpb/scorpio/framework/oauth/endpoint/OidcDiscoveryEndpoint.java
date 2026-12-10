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

    public OidcDiscoveryEndpoint(OidcDiscoveryService discoveryService, OidcKeyService keyService) {
        this.discoveryService = discoveryService;
        this.keyService = keyService;
    }

    @GetMapping(OauthConstants.Path.DISCOVERY)
    public Map<String, Object> discovery() {
        return discoveryService.document();
    }

    @GetMapping(OauthConstants.Path.JWKS)
    public Map<String, Object> jwks() {
        return keyService.jwks();
    }
}

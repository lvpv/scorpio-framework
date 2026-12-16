package com.lvpb.scorpio.framework.oauth.jwt;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OauthRs256JwtTest {

    @Test
    void signAndVerifyRoundTrip() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        KeyPair other = generator.generateKeyPair();
        String jwt = OauthRs256Jwt.sign(
                OauthRs256Jwt.rs256Header("kid-1"),
                Map.of("sub", "client-a", "exp", System.currentTimeMillis() / 1000L + 600),
                pair.getPrivate());
        OauthRs256Jwt.Parsed parsed = OauthRs256Jwt.verify(jwt, pair.getPublic());
        assertThat(parsed).isNotNull();
        assertThat(parsed.claim("sub")).isEqualTo("client-a");
        assertThat(OauthRs256Jwt.verify(jwt, other.getPublic())).isNull();
    }
}

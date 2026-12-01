package com.lvpb.scorpio.example.genericoauth;

import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 内存客户端注册表（L1 SPI；sys_client 归 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemoryAuthClientProvider implements AuthClientProvider {

    @Override
    public @Nullable ClientConfig findByClientId(String clientId) {
        if (!"demo-client".equals(clientId)) {
            return null;
        }
        return new ClientConfig(
                "demo-client",
                "demo-secret",
                true,
                "demo-subject",
                List.of(
                        AuthConstants.GRANT_TYPE_CLIENT_CREDENTIALS,
                        AuthConstants.GRANT_TYPE_PASSWORD),
                null,
                List.of("openid", "profile"),
                List.of("http://127.0.0.1/cb"),
                7200L,
                -1L,
                7200L,
                null);
    }
}

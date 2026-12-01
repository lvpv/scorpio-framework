package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.auth.constant.AuthConstants;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import com.lvpb.scorpio.framework.oauth.spi.ClientConfig;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 切片客户端注册表（sys_client 归 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class SliceAuthClientProvider implements AuthClientProvider {

    @Override
    public @Nullable ClientConfig findByClientId(String clientId) {
        if (!"slice-client".equals(clientId)) {
            return null;
        }
        return new ClientConfig(
                "slice-client",
                "slice-secret",
                true,
                "slice-subject",
                List.of(AuthConstants.GRANT_TYPE_CLIENT_CREDENTIALS),
                null,
                List.of("openid"),
                List.of("http://127.0.0.1/cb"),
                7200L,
                -1L,
                7200L,
                null);
    }
}

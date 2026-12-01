package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 切片实时认证器。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class SliceRealtimeAuthenticator implements RealtimeAuthenticator {

    @Override
    public @Nullable RealtimePrincipal authenticate(String token, String clientCode) {
        if (!"slice-token".equals(token)) {
            return null;
        }
        return new RealtimePrincipal(
                1L,
                1L,
                "slice",
                clientCode,
                UUID.randomUUID().toString().replace("-", ""),
                Set.of("USER"));
    }
}

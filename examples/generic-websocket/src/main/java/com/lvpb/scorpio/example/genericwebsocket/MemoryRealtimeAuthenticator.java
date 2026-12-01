package com.lvpb.scorpio.example.genericwebsocket;

import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 内存认证器（demo token）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemoryRealtimeAuthenticator implements RealtimeAuthenticator {

    @Override
    public @Nullable RealtimePrincipal authenticate(String token, String clientCode) {
        if (!"demo-token".equals(token)) {
            return null;
        }
        return new RealtimePrincipal(
                1L,
                100L,
                "demo",
                clientCode,
                UUID.randomUUID().toString().replace("-", ""),
                Set.of("USER"));
    }
}

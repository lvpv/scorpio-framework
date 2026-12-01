package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.sso.spi.SsoClientConfig;
import com.lvpb.scorpio.framework.sso.spi.SsoClientProvider;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 切片 SSO 接入方注册表。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class SliceSsoClientProvider implements SsoClientProvider {

    @Override
    public List<SsoClientConfig> loadClients() {
        return List.of(new SsoClientConfig(
                "slice-app",
                List.of("http://127.0.0.1:18081"),
                "slice-sso-secret",
                false,
                true,
                "http://127.0.0.1:18081",
                null));
    }
}

package com.lvpb.scorpio.example.genericsso;

import com.lvpb.scorpio.framework.sso.spi.SsoClientConfig;
import com.lvpb.scorpio.framework.sso.spi.SsoClientProvider;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 内存接入方注册表（L1 SPI）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemorySsoClientProvider implements SsoClientProvider {

    @Override
    public List<SsoClientConfig> loadClients() {
        return List.of(new SsoClientConfig(
                "demo-app",
                List.of("http://127.0.0.1:18092"),
                "demo-sso-secret",
                false,
                true,
                "http://127.0.0.1:18092",
                null));
    }
}

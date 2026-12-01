package com.lvpb.scorpio.example.genericcrypto;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.core.contract.PasswordEncoder;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 crypto：PasswordEncoder Bean 与脱敏门面可用。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericCryptoIT {

    /** 密码散列契约 */
    @Autowired
    private PasswordEncoder passwordEncoder;

    /** 脱敏服务 */
    @Autowired
    private DesensitizeService desensitizeService;

    /** BCrypt 往返 */
    @Test
    void passwordEncoderWorks() {
        String hash = passwordEncoder.encode("demo-pass");
        assertThat(passwordEncoder.matches("demo-pass", hash)).isTrue();
    }

    /** 手机号脱敏策略可用 */
    @Test
    void phoneDesensitizeWorks() {
        assertThat(desensitizeService).isNotNull();
        String masked = desensitizeService.desensitize("PHONE", "13812345678");
        assertThat(masked).contains("*");
        assertThat(masked).isNotEqualTo("13812345678");
    }
}

package com.lvpb.scorpio.framework.test.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.crypto.password.BcryptPasswordEncoder;
import org.junit.jupiter.api.Test;

/**
 * crypto 契约：BCrypt 散列与校验。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class CryptoUnitTests {

    /** 同明文两次散列不同但均可校验 */
    @Test
    void bcryptEncodeAndMatch() {
        BcryptPasswordEncoder encoder = BcryptPasswordEncoder.INSTANCE;
        String hash1 = encoder.encode("secret-1");
        String hash2 = encoder.encode("secret-1");
        assertThat(hash1).isNotEqualTo(hash2);
        assertThat(encoder.matches("secret-1", hash1)).isTrue();
        assertThat(encoder.matches("secret-1", hash2)).isTrue();
        assertThat(encoder.matches("wrong", hash1)).isFalse();
    }
}

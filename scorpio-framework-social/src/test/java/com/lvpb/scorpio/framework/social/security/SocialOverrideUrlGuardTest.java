package com.lvpb.scorpio.framework.social.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import org.junit.jupiter.api.Test;

class SocialOverrideUrlGuardTest {

    @Test
    void blankOverrideSkipped() {
        assertThatCode(() -> SocialOverrideUrlGuard.assertSafeOverride(null, "https://oapi.dingtalk.com/x"))
                .doesNotThrowAnyException();
        assertThatCode(() -> SocialOverrideUrlGuard.assertSafeOverride("  ", "https://oapi.dingtalk.com/x"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsPrivateOrLocal() {
        assertThatThrownBy(() -> SocialOverrideUrlGuard.assertSafeOverride(
                        "https://127.0.0.1/token", "https://127.0.0.1/token"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> SocialOverrideUrlGuard.assertSafeOverride(
                        "https://localhost/token", "https://localhost/token"))
                .isInstanceOf(BusinessException.class);
    }
}

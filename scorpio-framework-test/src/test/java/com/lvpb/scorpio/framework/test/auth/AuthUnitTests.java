package com.lvpb.scorpio.framework.test.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.auth.exception.AuthReason;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.strategy.PasswordHasher;
import org.junit.jupiter.api.Test;

/**
 * auth 纯逻辑：复合 loginId + 密码散列门面。
 *
 * @author lvpb
 * @since 2026-11-27
 */
class AuthUnitTests {

    /** 复合 loginId 双向一致 */
    @Test
    void compositeLoginIdBuildAndParse() {
        String id = CompositeLoginId.build(42L, 1001L);
        assertThat(id).isEqualTo("42-1001");
        assertThat(CompositeLoginId.parseUserId(id)).isEqualTo(1001L);
        assertThat(CompositeLoginId.parseTenantId(id)).isEqualTo(42L);
    }

    /** null 租户兜底平台租户 1 */
    @Test
    void compositeLoginIdPlatformTenantFallback() {
        assertThat(CompositeLoginId.build(null, 2001L)).isEqualTo("1-2001");
    }

    /** 非法格式 fail-fast */
    @Test
    void compositeLoginIdInvalidFormat() {
        assertThatThrownBy(() -> CompositeLoginId.parseUserId("bad-format"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(CompositeLoginId.parseUserIdSafely("bad-format")).isNull();
    }

    /** PasswordHasher 往返 */
    @Test
    void passwordHasherRoundTrip() {
        String hash = PasswordHasher.hash("MyPassword123!");
        assertThat(PasswordHasher.verify("MyPassword123!", hash)).isTrue();
        assertThat(PasswordHasher.verify("WrongPassword", hash)).isFalse();
    }

    /** 机制原因枚举稳定 */
    @Test
    void authReasonStableNames() {
        assertThat(AuthReason.AUTH_PROVIDER_REQUIRED.module()).isEqualTo("auth");
        assertThat(AuthReason.AUTH_PROVIDER_REQUIRED.reason()).isEqualTo("AUTH_PROVIDER_REQUIRED");
    }
}

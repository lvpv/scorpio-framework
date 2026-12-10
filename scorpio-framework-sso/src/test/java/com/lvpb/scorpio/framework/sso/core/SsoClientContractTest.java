package com.lvpb.scorpio.framework.sso.core;

import cn.dev33.satoken.sso.config.SaSsoClientConfig;
import cn.dev33.satoken.sso.config.SaSsoClientModel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SSO Client 开箱契约与 isSlo 闸门纯函数单测。
 *
 * @author lvpb
 * @since 2026-12-11
 */
class SsoClientContractTest {

    @Test
    void mode3_requiresSecretKey() {
        SaSsoClientConfig cfg = new SaSsoClientConfig();
        cfg.setServerUrl("http://127.0.0.1:19103");
        cfg.setIsHttp(true);
        cfg.setSecretKey("");
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> SsoClientContract.validateMode(cfg, "any.Dao"));
        assertTrue(ex.getMessage().contains("secret-key"));
    }

    @Test
    void mode3_okWithSecret() {
        SaSsoClientConfig cfg = new SaSsoClientConfig();
        cfg.setServerUrl("http://127.0.0.1:19103");
        cfg.setIsHttp(true);
        cfg.setSecretKey("shared-secret");
        assertDoesNotThrow(() -> SsoClientContract.validateMode(cfg, "cn.dev33.satoken.dao.SaTokenDaoDefaultImpl"));
    }

    @Test
    void mode2_rejectsMemoryDao() {
        SaSsoClientConfig cfg = new SaSsoClientConfig();
        cfg.setServerUrl("http://127.0.0.1:19103");
        cfg.setIsHttp(false);
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> SsoClientContract.validateMode(cfg, "cn.dev33.satoken.dao.SaTokenDaoDefaultImpl"));
        assertTrue(ex.getMessage().contains("Redis"));
    }

    @Test
    void mode2_okWithRedisDao() {
        SaSsoClientConfig cfg = new SaSsoClientConfig();
        cfg.setServerUrl("http://127.0.0.1:19103");
        cfg.setIsHttp(false);
        assertDoesNotThrow(
                () -> SsoClientContract.validateMode(cfg, "cn.dev33.satoken.dao.SaTokenDaoRedisJackson"));
    }

    @Test
    void blankServerUrl_fails() {
        SaSsoClientConfig cfg = new SaSsoClientConfig();
        cfg.setServerUrl(" ");
        cfg.setIsHttp(true);
        cfg.setSecretKey("x");
        assertThrows(IllegalStateException.class, () -> SsoClientContract.validateMode(cfg, null));
    }

    @Test
    void skipCenterLogout_whenIsSloFalse() {
        SaSsoClientModel model = new SaSsoClientModel();
        model.setIsSlo(false);
        assertTrue(SsoClientContract.skipCenterLogout(model));
    }

    @Test
    void skipCenterLogout_falseWhenNullOrTrue() {
        assertFalse(SsoClientContract.skipCenterLogout(null));
        SaSsoClientModel model = new SaSsoClientModel();
        model.setIsSlo(true);
        assertFalse(SsoClientContract.skipCenterLogout(model));
    }
}

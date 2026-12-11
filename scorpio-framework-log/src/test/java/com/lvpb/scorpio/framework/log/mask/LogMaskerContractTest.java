package com.lvpb.scorpio.framework.log.mask;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.constant.LogConstants;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 脱敏契约：敏感字段全遮；crypto 缺席时部分脱敏字段亦不泄原文。
 *
 * @author lvpb
 * @since 2026-12-12
 */
class LogMaskerContractTest {

    @AfterEach
    void unbind() {
        LogMasker.bindDesensitize(null);
    }

    @Test
    void passwordFieldFullyMasked() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("username", "admin");
        input.put("password", "secret-plain");
        String json = LogMasker.mask(input, new ScorpioLogProperties());
        assertNotNull(json);
        assertTrue(json.contains("admin"));
        assertTrue(json.contains(LogConstants.MASK_TEXT));
        assertFalse(json.contains("secret-plain"));
    }

    @Test
    void mobileWithoutCryptoStillNotPlaintext() {
        Map<String, Object> input = Map.of("mobile", "13800138000");
        String json = LogMasker.mask(input, new ScorpioLogProperties());
        assertNotNull(json);
        assertFalse(json.contains("13800138000"));
        assertTrue(json.contains(LogConstants.MASK_TEXT));
    }

    @Test
    void tokenAliasMasked() {
        Map<String, Object> input = Map.of("accessToken", "tok-abc");
        String json = LogMasker.mask(input, new ScorpioLogProperties());
        assertNotNull(json);
        assertFalse(json.contains("tok-abc"));
    }
}

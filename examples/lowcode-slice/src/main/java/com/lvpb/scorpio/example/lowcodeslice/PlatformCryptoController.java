package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.contract.PasswordEncoder;
import com.lvpb.scorpio.framework.core.contract.TextEncryptor;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台字段加密/脱敏探针（表单敏感字段复用同一 crypto 机制）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/crypto")
public class PlatformCryptoController {

    /** 持久化文本加密契约 */
    private final TextEncryptor textEncryptor;

    /** 脱敏门面 */
    private final DesensitizeService desensitizeService;

    /** 密码散列契约 */
    private final PasswordEncoder passwordEncoder;

    /**
     * @param textEncryptor      文本加密
     * @param desensitizeService 脱敏
     * @param passwordEncoder    密码散列
     */
    public PlatformCryptoController(TextEncryptor textEncryptor,
            DesensitizeService desensitizeService,
            PasswordEncoder passwordEncoder) {
        this.textEncryptor = textEncryptor;
        this.desensitizeService = desensitizeService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 回显字段加解密与脱敏样例。
     *
     * @param plain 明文样例
     * @param phone 手机号样例
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "form-secret") String plain,
            @RequestParam(defaultValue = "13812345678") String phone) {
        String cipher = textEncryptor.encrypt(plain);
        String roundTrip = textEncryptor.decrypt(cipher);
        String masked = desensitizeService.desensitize("PHONE", phone);
        String hash = passwordEncoder.encode("slice-pass");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("cipherNonEmpty", cipher != null && !cipher.isBlank());
        body.put("roundTripOk", plain.equals(roundTrip));
        body.put("phoneMasked", masked);
        body.put("passwordMatches", passwordEncoder.matches("slice-pass", hash));
        body.put("keyId", textEncryptor.currentKeyId());
        return ActionResult.success(body);
    }
}

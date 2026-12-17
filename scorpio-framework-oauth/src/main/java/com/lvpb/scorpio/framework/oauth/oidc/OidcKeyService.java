package com.lvpb.scorpio.framework.oauth.oidc;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.oauth.config.ScorpioOauthProperties;
import com.lvpb.scorpio.framework.oauth.jwt.OauthRs256Jwt;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

/**
 * OIDC RSA 签名密钥与 JWKS；支持目录落盘持久化。
 *
 * @author lvpb
 * @since 2026-12-10
 */
@Slf4j
public class OidcKeyService {

    private static final String STORE_FILE = "oidc-rsa.json";

    @Getter
    private final String keyId;

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;

    /**
     * 创建实例。
     *
     * @param oidc OIDC
     */
    public OidcKeyService(ScorpioOauthProperties.Oidc oidc) {
        StoredKey loaded = tryLoad(oidc.getKeyStoreDir());
        if (Objects.nonNull(loaded)) {
            this.keyId = loaded.keyId();
            this.privateKey = loaded.privateKey();
            this.publicKey = loaded.publicKey();
            log.info("[scorpio][oauth][oidc] RSA JWKS 密钥已从目录加载 kid={} dir={}",
                    keyId, oidc.getKeyStoreDir());
            return;
        }
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            this.privateKey = (RSAPrivateKey) pair.getPrivate();
            this.publicKey = (RSAPublicKey) pair.getPublic();
            this.keyId = UUID.randomUUID().toString().replace("-", "");
            persist(oidc.getKeyStoreDir(), keyId, privateKey, publicKey);
            log.info("[scorpio][oauth][oidc] RSA JWKS 密钥已生成 kid={} persist={}",
                    keyId, StringUtils.hasText(oidc.getKeyStoreDir()));
        } catch (Exception ex) {
            throw new IllegalStateException("OIDC RSA 密钥生成失败", ex);
        }
    }

    /**
     * 用 RS256 签发 id_token。
     *
     * @param claims JWT 载荷
     * @return 紧凑序列化 JWT
     */
    public String signIdToken(Map<String, Object> claims) {
        return OauthRs256Jwt.sign(OauthRs256Jwt.rs256Header(keyId), claims, privateKey);
    }

    /**
     * JWKS 文档（仅公钥）。
     *
     * @return {@code keys} 数组
     */
    public Map<String, Object> jwks() {
        Map<String, Object> jwk = new LinkedHashMap<>();
        jwk.put("kty", "RSA");
        jwk.put("use", "sig");
        jwk.put("alg", "RS256");
        jwk.put("kid", keyId);
        jwk.put("n", base64UrlUnsigned(publicKey.getModulus()));
        jwk.put("e", base64UrlUnsigned(publicKey.getPublicExponent()));
        return Map.of("keys", List.of(jwk));
    }

    private static StoredKey tryLoad(String dir) {
        if (!StringUtils.hasText(dir)) {
            return null;
        }
        Path file = Path.of(dir.trim(), STORE_FILE);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            Map<String, Object> json = JsonUtils.toMap(Files.readString(file, StandardCharsets.UTF_8));
            String kid = stringOf(json.get("kid"));
            byte[] pri = Base64.getDecoder().decode(stringOf(json.get("privateKeyPkcs8")));
            byte[] pub = Base64.getDecoder().decode(stringOf(json.get("publicKeyX509")));
            KeyFactory factory = KeyFactory.getInstance("RSA");
            RSAPrivateKey privateKey = (RSAPrivateKey) factory.generatePrivate(new PKCS8EncodedKeySpec(pri));
            RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(pub));
            return new StoredKey(kid, privateKey, publicKey);
        } catch (Exception ex) {
            throw new IllegalStateException("加载 OIDC 密钥失败: " + file, ex);
        }
    }

    private static void persist(String dir, String kid, RSAPrivateKey privateKey, RSAPublicKey publicKey) {
        if (!StringUtils.hasText(dir)) {
            return;
        }
        try {
            Path folder = Path.of(dir.trim());
            Files.createDirectories(folder);
            Path file = folder.resolve(STORE_FILE);
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("kid", kid);
            json.put("alg", "RS256");
            json.put("privateKeyPkcs8", Base64.getEncoder().encodeToString(privateKey.getEncoded()));
            json.put("publicKeyX509", Base64.getEncoder().encodeToString(publicKey.getEncoded()));
            Files.writeString(file, JsonUtils.toJson(json), StandardCharsets.UTF_8);
            log.info("[scorpio][oauth][oidc] RSA 密钥已写入 {}", file.toAbsolutePath());
        } catch (Exception ex) {
            throw new IllegalStateException("写入 OIDC 密钥失败: " + dir, ex);
        }
    }

    private static String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            byte[] trimmed = new byte[bytes.length - 1];
            System.arraycopy(bytes, 1, trimmed, 0, trimmed.length);
            bytes = trimmed;
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String stringOf(Object value) {
        return Objects.isNull(value) ? "" : String.valueOf(value);
    }

    private record StoredKey(String keyId, RSAPrivateKey privateKey, RSAPublicKey publicKey) {
    }
}

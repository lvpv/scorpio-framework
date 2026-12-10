package com.lvpb.scorpio.framework.oauth.oidc;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.signers.JWTSignerUtil;
import com.lvpb.scorpio.framework.oauth.config.ScorpioOauthProperties;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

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

    public OidcKeyService(ScorpioOauthProperties.Oidc oidc) {
        StoredKey loaded = tryLoad(oidc.getKeyStoreDir());
        if (loaded != null) {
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
            this.keyId = IdUtil.fastSimpleUUID();
            persist(oidc.getKeyStoreDir(), keyId, privateKey, publicKey);
            log.info("[scorpio][oauth][oidc] RSA JWKS 密钥已生成 kid={} persist={}",
                    keyId, StrUtil.isNotBlank(oidc.getKeyStoreDir()));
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
        JWT jwt = JWT.create();
        claims.forEach(jwt::setPayload);
        jwt.setSigner(JWTSignerUtil.rs256(privateKey));
        jwt.setHeader("kid", keyId);
        jwt.setHeader("typ", "JWT");
        return jwt.sign();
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
        if (StrUtil.isBlank(dir)) {
            return null;
        }
        Path file = Path.of(dir.trim(), STORE_FILE);
        if (!FileUtil.exist(file.toFile())) {
            return null;
        }
        try {
            JSONObject json = JSONUtil.readJSONObject(file.toFile(), StandardCharsets.UTF_8);
            String kid = json.getStr("kid");
            byte[] pri = Base64.decode(json.getStr("privateKeyPkcs8"));
            byte[] pub = Base64.decode(json.getStr("publicKeyX509"));
            KeyFactory factory = KeyFactory.getInstance("RSA");
            RSAPrivateKey privateKey = (RSAPrivateKey) factory.generatePrivate(new PKCS8EncodedKeySpec(pri));
            RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(pub));
            return new StoredKey(kid, privateKey, publicKey);
        } catch (Exception ex) {
            throw new IllegalStateException("加载 OIDC 密钥失败: " + file, ex);
        }
    }

    private static void persist(String dir, String kid, RSAPrivateKey privateKey, RSAPublicKey publicKey) {
        if (StrUtil.isBlank(dir)) {
            return;
        }
        Path folder = Path.of(dir.trim());
        FileUtil.mkdir(folder.toFile());
        Path file = folder.resolve(STORE_FILE);
        JSONObject json = new JSONObject();
        json.set("kid", kid);
        json.set("alg", "RS256");
        json.set("privateKeyPkcs8", Base64.encode(privateKey.getEncoded()));
        json.set("publicKeyX509", Base64.encode(publicKey.getEncoded()));
        FileUtil.writeString(json.toStringPretty(), file.toFile(), StandardCharsets.UTF_8);
        log.info("[scorpio][oauth][oidc] RSA 密钥已写入 {}", file.toAbsolutePath());
    }

    private static String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            byte[] trimmed = new byte[bytes.length - 1];
            System.arraycopy(bytes, 1, trimmed, 0, trimmed.length);
            bytes = trimmed;
        }
        return Base64.encodeUrlSafe(bytes);
    }

    private record StoredKey(String keyId, RSAPrivateKey privateKey, RSAPublicKey publicKey) {
    }
}

package com.lvpb.scorpio.framework.crypto.config;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.crypto.constant.CryptoConstants;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * 密钥自举 EPP（23 号规格——forge 同款能力、路径简化）
 *
 * <p><b>职责</b>：{@code master-key / global-key / global-key-id} 三键未显式配置时，
 * 首启生成并持久化 {@code ~/.scorpio/secrets/crypto.properties}（0600），以属性源
 * addFirst 注入——后续启动读取同一份，密钥稳定。主密钥<b>永不进业务库</b>
 * （Q1 裁决），自举文件是主密钥的合法载体之一（另可环境变量/yml 显式配置）。</p>
 *
 * <p><b>与 forge 的差异（路径简化）</b>：</p>
 * <ul>
 *   <li>显式配置探测用 {@code environment.getProperty}（占位符已解析）——
 *   {@code ${MASTER:}} 空默认不会误判为显式，免逐源遍历</li>
 *   <li>并发首启不用文件锁——临时文件 + 原子 move <b>不带替换</b>：
 *   落败方收 FileAlreadyExistsException 即转读胜者文件（短重试至写入完成），
 *   文件系统原子性代替锁协议</li>
 *   <li>文件损坏/缺键 <b>fail-fast 抛错绝不重生成</b>——重新生成主密钥会孤立
 *   已信封化的全部租户密钥（不可逆事故），宁拒启动</li>
 * </ul>
 *
 * <p>多实例共享主机注意：各实例默认共用同一份自举文件（共享主密钥）——
 * 需实例隔离时显式配置 bootstrap-file 各自指向。</p>
 *
 * <p>注册：META-INF/spring.factories（EPP 走旧注册机制，非 imports 文件）。</p>
 *
 * @author lvpb
 */
public class CryptoSecretEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    /**
     * 自举文件允许的键（白名单——出现其他键即拒，防手工编辑混入无关配置）
     */
    private static final Set<String> ALLOWED_FILE_KEYS = Set.of(
            CryptoConstants.MASTER_KEY_PROPERTY,
            CryptoConstants.GLOBAL_KEY_PROPERTY,
            CryptoConstants.GLOBAL_KEY_ID_PROPERTY);

    /**
     * 合法密钥字节长度档（AES/SM4 通用——SM4 用 16）
     */
    private static final int[] KEY_LENGTHS = {16, 24, 32};

    /**
     * 并发首启落败后的读取重试次数（胜者写入中——间隔重试至完成）
     */
    private static final int READ_RETRY_TIMES = 10;

    /**
     * 读取重试间隔（毫秒）
     */
    private static final long READ_RETRY_INTERVAL_MS = 100L;

    /**
     * keyId 自举前缀
     */
    private static final String KEY_ID_PREFIX = "bootstrap-";

    /**
     * 自举目录权限（仅属主 rwx——0700）
     */
    private static final Set<PosixFilePermission> DIRECTORY_PERMISSIONS = Set.of(
            PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE);

    /**
     * 自举文件权限（仅属主 rw——0600）
     */
    private static final Set<PosixFilePermission> FILE_PERMISSIONS = Set.of(
            PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);

    /**
     * 随机源（密钥/keyId 生成——线程安全）
     */
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 自举主流程：开关检测 → 显式配置探测 → 文件生成/读取 → 合并 → addFirst。
     * @param environment 环境上下文
     * @param application 应用（本实现未用）
     */
    @Override
    public void postProcessEnvironment(@NonNull ConfigurableEnvironment environment, @NonNull SpringApplication application) {
        if (!isBootstrapEnabled(environment)) {
            return;
        }
        Map<String, Object> explicit = collectExplicit(environment);
        if (explicit.keySet().containsAll(ALLOWED_FILE_KEYS)) {
            // 三键全显式——自举无事可做，仅校验（fail-fast 早于装配）
            validate(explicit);
            return;
        }
        Map<String, Object> merged = new LinkedHashMap<>(loadOrCreateFile(environment));
        merged.putAll(explicit);
        validate(merged);
        environment.getPropertySources().remove(CryptoConstants.BOOTSTRAP_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addFirst(
                new MapPropertySource(CryptoConstants.BOOTSTRAP_PROPERTY_SOURCE_NAME, merged));
    }

    /**
     * EPP 顺序：config-data 之后（yml/profile 已加载，显式探测才完整）。
     * @return ConfigDataEnvironmentPostProcessor.ORDER + 1
     */
    @Override
    public int getOrder() {
        // 在 config-data 之后——yml/profile 已加载，显式配置探测才完整
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }

    /**
     * 自举开关（未配置默认开）。
     *
     * @param environment 环境上下文
     * @return true 开启
     */
    private boolean isBootstrapEnabled(ConfigurableEnvironment environment) {
        String value = environment.getProperty(CryptoConstants.BOOTSTRAP_ENABLED_PROPERTY);
        return StrUtil.isBlank(value) || Boolean.parseBoolean(value.trim());
    }

    /**
     * 探测三键的显式配置（占位符已解析——yml/env 均可命中；不可解析占位符视为未配置）。
     * @param environment 环境上下文
     * @return 已显式配置的键值
     */
    private Map<String, Object> collectExplicit(ConfigurableEnvironment environment) {
        Map<String, Object> explicit = new LinkedHashMap<>();
        for (String key : ALLOWED_FILE_KEYS) {
            try {
                String value = environment.getProperty(key);
                if (StrUtil.isNotBlank(value)) {
                    explicit.put(key, value.trim());
                }
            } catch (IllegalArgumentException e) {
                // 占位符不可解析（如 ${MASTER} 未定义）——不视为显式，
                // 后续属性绑定阶段会以原始占位符错误暴露，此处不吞不拦
            }
        }
        return explicit;
    }

    /**
     * 自举文件读取或首启生成（已存在则校验读取；并发首启落败方转读胜者）。
     * @param environment 环境上下文
     * @return 三键值
     */
    private Map<String, Object> loadOrCreateFile(ConfigurableEnvironment environment) {
        Path file = resolveFile(environment);
        Map<String, Object> existing = readValidated(file);
        if (ObjectUtil.isNotNull(existing)) {
            return existing;
        }
        Map<String, Object> generated = generate();
        try {
            writeAtomically(file, generated);
            return generated;
        } catch (java.nio.file.FileAlreadyExistsException e) {
            // 并发首启竞争落败——胜者已落盘，读胜者（短重试至写入完成）
            Map<String, Object> winner = readWithRetry(file);
            if (ObjectUtil.isNull(winner)) {
                throw new IllegalStateException("自举密钥文件竞争读取超时: " + file);
            }
            return winner;
        } catch (IOException e) {
            throw new IllegalStateException("自举密钥文件写入失败: " + file, e);
        }
    }

    /**
     * 解析自举文件路径（默认 ~/.scorpio/secrets/crypto.properties）。
     * @param environment 环境上下文
     * @return 文件路径
     */
    private Path resolveFile(ConfigurableEnvironment environment) {
        String configured = environment.getProperty(CryptoConstants.BOOTSTRAP_FILE_PROPERTY);
        return StrUtil.isNotBlank(configured)
                ? Path.of(configured.trim())
                : Path.of(System.getProperty("user.home"), ".scorpio", "secrets", "crypto.properties");
    }

    /**
     * 生成三键（32 字节主密钥 / 16 字节全局密钥 / bootstrap-{随机} keyId）。
     * @return 三键值
     */
    private Map<String, Object> generate() {
        Map<String, Object> generated = new LinkedHashMap<>();
        generated.put(CryptoConstants.MASTER_KEY_PROPERTY, generateBase64Key(CryptoConstants.MASTER_KEY_BYTES));
        generated.put(CryptoConstants.GLOBAL_KEY_PROPERTY, generateBase64Key(CryptoConstants.GLOBAL_KEY_BYTES));
        generated.put(CryptoConstants.GLOBAL_KEY_ID_PROPERTY, generateKeyId());
        return generated;
    }

    /**
     * 生成随机密钥。
     * @param keyBytes 字节数
     * @return Base64 密钥
     */
    private String generateBase64Key(int keyBytes) {
        byte[] key = new byte[keyBytes];
        secureRandom.nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    /**
     * 生成 keyId（bootstrap- 前缀 + 8 字节随机 url-safe）。
     * @return keyId
     */
    private String generateKeyId() {
        byte[] suffix = new byte[8];
        secureRandom.nextBytes(suffix);
        return KEY_ID_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(suffix);
    }

    /**
     * 读取并校验自举文件（缺键 fail-fast 绝不重生成——重新生成会孤立已信封化的租户密钥）。
     * @param file 文件路径
     * @return 三键值；文件不存在 null
     */
    private Map<String, Object> readValidated(Path file) {
        if (!Files.exists(file)) {
            return null;
        }
        Map<String, Object> keys = readProperties(file);
        for (String key : ALLOWED_FILE_KEYS) {
            if (!keys.containsKey(key)) {
                throw new IllegalStateException("自举密钥文件缺键: " + key + "（" + file
                        + "）——严禁删除后重启重新生成，请从密钥治理备份恢复");
            }
        }
        return keys;
    }

    /**
     * 竞争落败方的读取重试（胜者写入中——间隔重试至完成）。
     * @param file 文件路径
     * @return 三键值；超时 null
     */
    private Map<String, Object> readWithRetry(Path file) {
        for (int i = 0; i < READ_RETRY_TIMES; i++) {
            try {
                Map<String, Object> keys = readValidated(file);
                if (ObjectUtil.isNotNull(keys)) {
                    return keys;
                }
            } catch (IllegalStateException e) {
                // 胜者可能仍处写入中间态（读取即校验）——继续重试
            }
            try {
                Thread.sleep(READ_RETRY_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("自举密钥文件竞争读取被中断: " + file, e);
            }
        }
        return null;
    }

    /**
     * 属性文件读取（白名单外配置键即拒——防手工编辑混入）。
     * @param file 文件路径
     * @return 键值
     */
    private Map<String, Object> readProperties(Path file) {
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
        } catch (IOException e) {
            throw new UncheckedIOException("自举密钥文件读取失败: " + file, e);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (String name : properties.stringPropertyNames()) {
            if (!ALLOWED_FILE_KEYS.contains(name)) {
                throw new IllegalStateException("自举密钥文件包含不允许的配置键: " + name + "（" + file + "）");
            }
            result.put(name, properties.getProperty(name));
        }
        return result;
    }

    /**
     * 原子落盘（临时文件 + move 不带替换——并发后到方收 FileAlreadyExistsException 即输）。
     * @param file 目标文件
     * @param keys 三键值
     */
    private void writeAtomically(Path file, Map<String, Object> keys) throws IOException {
        Path directory = file.getParent();
        if (ObjectUtil.isNull(directory)) {
            throw new IllegalStateException("自举密钥文件必须有父目录: " + file);
        }
        Files.createDirectories(directory);
        tightenPermissions(directory, DIRECTORY_PERMISSIONS);
        Path temporary = Files.createTempFile(directory, ".scorpio-crypto-", ".tmp");
        try {
            tightenPermissions(temporary, FILE_PERMISSIONS);
            Properties properties = new Properties();
            keys.forEach((key, value) -> properties.setProperty(key, String.valueOf(value)));
            try (OutputStream output = Files.newOutputStream(temporary)) {
                properties.store(output, "Generated by Scorpio crypto bootstrap. Do not commit this file.");
            }
            try {
                // 不带 REPLACE_EXISTING——并发竞争时后到方抛 FileAlreadyExistsException
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file);
            }
            tightenPermissions(file, FILE_PERMISSIONS);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * 合并终态校验（Base64 合法 + 长度档 + keyId 模式）。
     * @param keys 键值
     */
    private void validate(Map<String, Object> keys) {
        validateBase64Key(CryptoConstants.MASTER_KEY_PROPERTY, keys);
        validateBase64Key(CryptoConstants.GLOBAL_KEY_PROPERTY, keys);
        Object keyId = keys.get(CryptoConstants.GLOBAL_KEY_ID_PROPERTY);
        if (ObjectUtil.isNull(keyId) || !CryptoConstants.KEY_ID_PATTERN.matcher(String.valueOf(keyId)).matches()) {
            throw new IllegalStateException(CryptoConstants.GLOBAL_KEY_ID_PROPERTY
                    + " 必须匹配 [A-Za-z0-9_-]{1,32}: " + keyId);
        }
    }

    /**
     * 单键校验（Base64 解码 + 16/24/32 字节档）。
     * @param keyName 键名
     * @param keys 键值
     */
    private void validateBase64Key(String keyName, Map<String, Object> keys) {
        Object value = keys.get(keyName);
        String key = ObjectUtil.isNull(value) ? null : String.valueOf(value);
        if (StrUtil.isBlank(key)) {
            throw new IllegalStateException(keyName + " 不可为空");
        }
        int length;
        try {
            length = Base64.getDecoder().decode(key).length;
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(keyName + " 必须是合法 Base64 编码", e);
        }
        boolean valid = false;
        for (int allowed : KEY_LENGTHS) {
            if (length == allowed) {
                valid = true;
                break;
            }
        }
        if (!valid) {
            throw new IllegalStateException(keyName + " 必须是 Base64 编码的 16/24/32 字节密钥（当前 " + length + " 字节）");
        }
    }

    /**
     * 收紧文件系统权限（非 Posix 文件系统静默跳过）。
     * @param path 路径
     * @param permissions 目标权限
     */
    private void tightenPermissions(Path path, Set<PosixFilePermission> permissions) {
        try {
            if (ObjectUtil.isNotNull(Files.getFileAttributeView(path, PosixFileAttributeView.class))) {
                Files.setPosixFilePermissions(path, permissions);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("收紧自举密钥文件权限失败: " + path, e);
        }
    }
}

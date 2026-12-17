package com.lvpb.scorpio.framework.file.service;

import java.util.Objects;
import java.util.UUID;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.constant.FileConstants;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.spi.FileAccessContext;
import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.spi.FileRole;
import com.lvpb.scorpio.framework.file.spi.ReadPurpose;
import com.lvpb.scorpio.framework.file.store.FileGrantStore;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileMetadataStore;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * HMAC 短票。票内含 fileId、tenantId、purpose、exp、audienceVersion、keyId，另加委托位。
 *
 * <p>库文件批量票会验受众；附着文件只有 {@link #issueDelegatedTickets} 能签。
 * 密钥轮换时上一把密钥在过期前仍可验。</p>
 *
 * @author lvpb
 * @since 2026-12-13
 */
public class FileTicketService {

    private static final String DEFAULT_TICKET_PREFIX = "/file/content?ticket=";

    private final FileMetadataStore metadataStore;
    private final FileGrantStore grantStore;
    private final ScorpioFileProperties properties;
    private final String currentSecret;
    private final String currentKeyId;
    private final @Nullable String previousSecret;
    private final @Nullable String previousKeyId;

    /**
     * @param metadataStore 元数据
     * @param grantStore    授权
     * @param properties    配置（密钥与 TTL、公开前缀）
     */
    public FileTicketService(FileMetadataStore metadataStore, FileGrantStore grantStore,
                             ScorpioFileProperties properties) {
        this.metadataStore = metadataStore;
        this.grantStore = grantStore;
        this.properties = properties;
        this.currentSecret = material(properties.getPresignHmacSecret(), true);
        this.currentKeyId = keyIdOf(this.currentSecret);
        if ((StringUtils.hasText(properties.getPresignHmacSecretPrevious()))) {
            this.previousSecret = material(properties.getPresignHmacSecretPrevious(), false);
            this.previousKeyId = keyIdOf(this.previousSecret);
        } else {
            this.previousSecret = null;
            this.previousKeyId = null;
        }
    }

    /**
     * 已签发的票。
     *
     * @param fileId           文件
     * @param tenantId         租户
     * @param purpose          用途（签死在票内）
     * @param exp              过期毫秒
     * @param audienceVersion  签发时的受众版本
     * @param keyId            密钥标识
     * @param delegated        是否委托票（附着文件）
     * @author lvpb
     * @since 2026-12-13
     */
    public record FileTicket(
            String fileId,
            long tenantId,
            ReadPurpose purpose,
            long exp,
            int audienceVersion,
            String keyId,
            boolean delegated) {
    }

    /**
     * 库文件浏览票。PUBLIC 返回稳定公开 URL；附着文件跳过；受众不通过的不出现在结果里。
     *
     * @param fileIds 文件 ID
     * @return fileId → URL
     */
    public Map<String, String> issueBrowseTickets(Collection<String> fileIds) {
        return issueBrowseTickets(fileIds, DEFAULT_TICKET_PREFIX);
    }

    /**
     * @param fileIds   文件 ID
     * @param urlPrefix 短票 URL 前缀，已含 {@code ticket=}
     * @return fileId → URL
     */
    public Map<String, String> issueBrowseTickets(Collection<String> fileIds, String urlPrefix) {
        Long tenantId = requireTenant();
        Map<String, String> urls = new LinkedHashMap<>();
        if (Objects.isNull(fileIds)) {
            return urls;
        }
        FileAccessContext context = currentContext();
        for (String fileId : fileIds) {
            if ((!StringUtils.hasText(fileId))) {
                continue;
            }
            Optional<FileMetadata> found = metadataStore.findByFileId(tenantId, fileId.trim())
                    .filter(row -> !row.deleted());
            if (found.isEmpty()) {
                continue;
            }
            FileMetadata metadata = found.get();
            if (metadata.role() == FileRole.ATTACHED) {
                continue;
            }
            if (metadata.audience() == FileAudience.PUBLIC) {
                String pub = publicUrl(metadata);
                if (Objects.nonNull(pub)) {
                    urls.put(metadata.fileId(), pub);
                }
                continue;
            }
            try {
                FileAccessGuard.assertReadable(metadata, context, grantStore);
            } catch (FrameworkException ex) {
                continue;
            }
            urls.put(metadata.fileId(), urlPrefix(urlPrefix) + issueToken(metadata, ReadPurpose.BROWSE, false));
        }
        return urls;
    }

    /**
     * 委托签发（调用方已完成父数据鉴权）。不验受众。仅进程内 API。
     *
     * @param fileIds 文件 ID
     * @param purpose 用途
     * @return fileId → URL
     */
    public Map<String, String> issueDelegatedTickets(Collection<String> fileIds, ReadPurpose purpose) {
        return issueDelegatedTickets(fileIds, purpose, DEFAULT_TICKET_PREFIX);
    }

    /**
     * @param fileIds   文件 ID
     * @param purpose   用途
     * @param urlPrefix 短票 URL 前缀
     * @return fileId → URL
     */
    public Map<String, String> issueDelegatedTickets(Collection<String> fileIds, ReadPurpose purpose,
                                                     String urlPrefix) {
        Long tenantId = requireTenant();
        ReadPurpose effective = Objects.isNull(purpose) ? ReadPurpose.BROWSE : purpose;
        Map<String, String> urls = new LinkedHashMap<>();
        if (Objects.isNull(fileIds)) {
            return urls;
        }
        for (String fileId : fileIds) {
            if ((!StringUtils.hasText(fileId))) {
                continue;
            }
            FileMetadata metadata = metadataStore.findByFileId(tenantId, fileId.trim())
                    .filter(row -> !row.deleted())
                    .orElseThrow(() -> new FrameworkException(FileReason.FILE_NOT_FOUND));
            urls.put(metadata.fileId(), urlPrefix(urlPrefix) + issueToken(metadata, effective, true));
        }
        return urls;
    }

    /**
     * 校验签名与过期。受众版本由打开侧再查。
     *
     * @param token 票
     * @return 票；无效 empty
     */
    public Optional<FileTicket> verify(@Nullable String token) {
        if ((!StringUtils.hasText(token))) {
            return Optional.empty();
        }
        int dot = token.lastIndexOf('.');
        if (dot <= 0 || dot == token.length() - 1) {
            return Optional.empty();
        }
        String body = token.substring(0, dot);
        String sig = token.substring(dot + 1);
        String secret = null;
        if (hmac(body, currentSecret).equals(sig)) {
            secret = currentSecret;
        } else if (Objects.nonNull(previousSecret) && hmac(body, previousSecret).equals(sig)) {
            secret = previousSecret;
        }
        if (Objects.isNull(secret)) {
            return Optional.empty();
        }
        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(body), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        String[] parts = payload.split("\\|", -1);
        if (parts.length != 7) {
            return Optional.empty();
        }
        long exp;
        int version;
        try {
            exp = Long.parseLong(parts[3]);
            version = Integer.parseInt(parts[4]);
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
        if (System.currentTimeMillis() > exp) {
            return Optional.empty();
        }
        String keyId = parts[5];
        if (secret == currentSecret && !currentKeyId.equals(keyId)) {
            return Optional.empty();
        }
        if (secret == previousSecret && (Objects.isNull(previousKeyId) || !previousKeyId.equals(keyId))) {
            return Optional.empty();
        }
        ReadPurpose purpose;
        try {
            purpose = ReadPurpose.valueOf(parts[2]);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        long tenantId;
        try {
            tenantId = Long.parseLong(parts[1]);
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
        return Optional.of(new FileTicket(parts[0], tenantId, purpose, exp, version, keyId, "1".equals(parts[6])));
    }

    /**
     * PUBLIC 稳定地址。非公开返回 null。
     *
     * @param metadata 元数据
     * @return URL 或 null
     */
    public @Nullable String publicUrl(FileMetadata metadata) {
        if (Objects.isNull(metadata) || metadata.deleted() || metadata.audience() != FileAudience.PUBLIC) {
            return null;
        }
        return properties.resolvedPublicPrefix() + "/" + metadata.fileId() + "/content";
    }

    /**
     * 旁路短票原文（S3 回落 / 分享 / 邮件）。不含 URL 前缀。
     *
     * @param metadata 文件
     * @param purpose  用途
     * @return 令牌
     */
    public String issueRaw(FileMetadata metadata, ReadPurpose purpose) {
        return issueToken(metadata, Objects.isNull(purpose) ? ReadPurpose.DOWNLOAD : purpose, false);
    }

    private String issueToken(FileMetadata metadata, ReadPurpose purpose, boolean delegated) {
        Duration ttl = Objects.isNull(properties.getPresignedUrlTtl())
                ? Duration.ofMinutes(5) : properties.getPresignedUrlTtl();
        if (ttl.compareTo(Duration.ofHours(1)) > 0) {
            ttl = Duration.ofHours(1);
        }
        long exp = System.currentTimeMillis() + ttl.toMillis();
        String payload = String.join("|",
                metadata.fileId(),
                String.valueOf(metadata.tenantId()),
                purpose.name(),
                String.valueOf(exp),
                String.valueOf(metadata.audienceVersion()),
                currentKeyId,
                delegated ? "1" : "0");
        String body = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + hmac(body, currentSecret);
    }

    private static String urlPrefix(String urlPrefix) {
        return (!StringUtils.hasText(urlPrefix) ? DEFAULT_TICKET_PREFIX : urlPrefix);
    }

    private static String material(@Nullable String configured, boolean randomIfBlank) {
        if ((StringUtils.hasText(configured))) {
            return FileConstants.PRESIGN_HMAC_SALT + ":" + configured;
        }
        if (!randomIfBlank) {
            return FileConstants.PRESIGN_HMAC_SALT + ":";
        }
        return FileConstants.PRESIGN_HMAC_SALT + ":" + UUID.randomUUID().toString().replace("-", "");
    }

    private static String keyIdOf(String secret) {
        String hex = com.lvpb.scorpio.framework.core.util.Digests.sha256(secret);
        return hex.substring(0, 8);
    }

    private static String hmac(String body, String secret) {
        return hmacSha256Hex(secret.getBytes(StandardCharsets.UTF_8), body);
    }

    private static Long requireTenant() {
        Long tenantId = TenantContext.getTenantId();
        if (Objects.isNull(tenantId)) {
            throw new FrameworkException(FileReason.FILE_TENANT_REQUIRED);
        }
        return tenantId;
    }

    private static FileAccessContext currentContext() {
        Set<String> permissions = UserContext.getPermissions();
        List<String> list = Objects.isNull(permissions) ? List.of() : List.copyOf(permissions);
        Set<String> roles = UserContext.getRoleKeys();
        boolean admin = list.contains("file:admin")
                || list.contains("*")
                || list.contains(UserInfo.PERMISSION_ALL)
                || (Objects.nonNull(roles) && (roles.contains(UserInfo.ROLE_SUPER_ADMIN) || roles.contains("admin")));
        return new FileAccessContext(TenantContext.getTenantId(), UserContext.getUserId(), admin, null, list);
    }

    private static String hmacSha256Hex(byte[] key, String body) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(
                    mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }
}

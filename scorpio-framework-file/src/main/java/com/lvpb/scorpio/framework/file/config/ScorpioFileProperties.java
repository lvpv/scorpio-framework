package com.lvpb.scorpio.framework.file.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * file 配置面（契约 24）。
 *
 * <p>主开关 {@code profile}：path / object / transfer / library / ops。默认未写时由装配解析为 path（无 Store）或失败（有 Store）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.file")
public class ScorpioFileProperties {

    public static final String PROFILE_PATH = "path";
    /**
     * 档位：对象。
     */
    public static final String PROFILE_OBJECT = "object";
    /**
     * 档位：TRANSFER。
     */
    public static final String PROFILE_TRANSFER = "transfer";
    /**
     * 档位：LIBRARY。
     */
    public static final String PROFILE_LIBRARY = "library";
    /**
     * 档位：OPS。
     */
    public static final String PROFILE_OPS = "ops";

    /**
     * 持久化：EPHEMERAL。
     */
    public static final String PERSISTENCE_EPHEMERAL = "ephemeral";
    /**
     * 持久化：DURABLE。
     */
    public static final String PERSISTENCE_DURABLE = "durable";

    /**
     * EXPOSUREEMBEDDED。
     */
    public static final String EXPOSURE_EMBEDDED = "embedded";
    /**
     * EXPOSUREEXTERNAL。
     */
    public static final String EXPOSURE_EXTERNAL = "external";

    /**
     * 访问NONE。
     */
    public static final String ACCESS_NONE = "none";
    /**
     * 访问登录。
     */
    public static final String ACCESS_LOGIN = "login";

    /** 模块总开关 */
    private boolean enabled = true;

    /**
     * 能力档位。空=由装配按 Store 是否在场解析（无 Store→path；有 Store→启动失败，须显式 library/ops）。
     */
    private String profile = "";

    /** 台账：ephemeral（进程内）或 durable（JDBC）；仅 library/ops 有意义 */
    private String persistence = PERSISTENCE_EPHEMERAL;

    /** false：跳过配额与占用汇总；library 下单文件上限与受众仍在 */
    private boolean governance = true;

    /** library/ops：无租户上下文是否拒绝（默认 true） */
    private boolean requireTenant = true;

    /** true：放开扩展名白名单（危险黑名单仍生效） */
    private boolean allowAllTypes = false;

    /**
     * path 档对外域名：{@code scheme://host[:port]}，无路径、无尾斜杠。path 档必填。
     */
    private String domain = "";

    /**
     * path 档 URL 路径前缀（默认 {@code /files}），与 {@link #publicContentPathPrefix} 分开。
     */
    private String publicPathPrefix = "/files";

    /** library PUBLIC 稳定 URL 前缀，打开路径为 {@code {prefix}/{fileId}/content} */
    private String publicContentPathPrefix = "/file/public";

    /** path 暴露方式：embedded（应用内静态映射）或 external（Nginx/CDN） */
    private String exposure = EXPOSURE_EMBEDDED;

    /** path 访问阶：none（URL 即能力）或 login（须由业务 HTTP 门验登录后再 readByKey） */
    private String access = ACCESS_NONE;

    /** 单文件大小上限 */
    private String maxFileSize = "100MB";

    /** 租户总容量缺省（仅 governance 开启时） */
    private String maxTenantBytes = "10GB";

    /** 扩展名白名单（小写）；allow-all=false 时生效 */
    private List<String> allowedTypes = new ArrayList<>(List.of(
            "jpg", "jpeg", "png", "gif", "webp", "pdf",
            "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "csv", "zip", "dmg"));

    /** 危险扩展名黑名单（不可关） */
    private List<String> dangerousTypes = new ArrayList<>(List.of(
            "jsp", "jspx", "php", "asp", "aspx", "exe", "bat", "cmd", "sh",
            "html", "htm", "js", "vue", "svg", "jar", "war", "dll", "so"));

    /** 短票 / 预签名 TTL 缺省 */
    private Duration presignedUrlTtl = Duration.ofMinutes(5);

    /** HMAC 密钥；空=进程级随机 */
    private String presignHmacSecret = "";

    /** 上一把 HMAC 密钥（轮换重叠一个 TTL） */
    private String presignHmacSecretPrevious = "";

    /** 删除宽限期 */
    private Duration deleteGracePeriod = Duration.ofDays(7);

    private Multipart multipart = new Multipart();

    private Audit audit = new Audit();

    /** 本地存储根路径（与 base-path 同义；优先 basePath） */
    private String localStoragePath = "./data/file";

    /** 本地存储根（契约 24 名）；空则回落 {@link #localStoragePath} */
    private String basePath = "";

    /**
     * @return 规范化后的 profile，空串表示未写
     */
    public String normalizedProfile() {
        return Objects.isNull(profile) ? "" : profile.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * @return 是否 path / object / transfer（无台账档）
     */
    public boolean isPathLike() {
        String p = normalizedProfile();
        return PROFILE_PATH.equals(p) || PROFILE_OBJECT.equals(p) || PROFILE_TRANSFER.equals(p);
    }

    /**
     * @return 是否 library / ops
     */
    public boolean isLibraryLike() {
        String p = normalizedProfile();
        return PROFILE_LIBRARY.equals(p) || PROFILE_OPS.equals(p);
    }

    /**
     * @return persistence=durable
     */
    public boolean isDurablePersistence() {
        return PERSISTENCE_DURABLE.equalsIgnoreCase(persistence);
    }

    /**
     * @return 磁盘根
     */
    public String resolvedBasePath() {
        if (StringUtils.hasText(basePath)) {
            return basePath.trim();
        }
        return !StringUtils.hasText(localStoragePath) ? "./data/file" : localStoragePath.trim();
    }

    /**
     * @return 去掉尾部斜杠的 path URL 前缀
     */
    public String resolvedPublicPathPrefix() {
        String prefix = !StringUtils.hasText(publicPathPrefix) ? "/files" : publicPathPrefix.trim();
        while (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        if (!prefix.startsWith("/")) {
            prefix = "/" + prefix;
        }
        return prefix;
    }

    /**
     * @return 去掉尾部斜杠的 library PUBLIC 前缀
     */
    public String resolvedPublicPrefix() {
        String prefix = !StringUtils.hasText(publicContentPathPrefix)
                ? "/file/public" : publicContentPathPrefix.trim();
        while (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix;
    }

    /**
     * @return 去掉尾斜杠的 domain
     */
    public String resolvedDomain() {
        String value = Objects.isNull(domain) ? "" : domain.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    @Data
    public static class Multipart {
        private Duration activeTimeout = Duration.ofMinutes(30);
        private Duration pausedRetention = Duration.ofDays(7);
        private int maxParts = 10000;
    }

    @Data
    public static class Audit {
        private boolean enabled = true;
        /** 免审计扩展名 */
        private List<String> auditExemptTypes = new ArrayList<>();
        private boolean previewAuditEnabled = false;
        private Duration retention = Duration.ofDays(180);
    }
}

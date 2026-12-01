package com.lvpb.scorpio.framework.file.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * file 配置面（31 号 Q1/Q6/Q7/Q8/Q9——全键有消费点纪律）。
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.file")
public class ScorpioFileProperties {

    /**
     * 模块总开关
     */
    private boolean enabled = true;

    /**
     * 极简档（Q8——true：PRIVATE 缺省/跳 ACL/跳配额[单文件上限保留]/秒传分片统计底座照常；
     * false 缺省：平台形态四态+ACL+配额完整。砍治理门槛不砍能力——升级路径连续数据零迁移）
     */
    private boolean simpleMode = false;

    /**
     * 传输端点开关（Q1——默认 false：FileEndpoint 不注册；true 开箱即得 /file/** 通用端点）
     */
    private boolean endpointEnabled = false;
    /**
     * 单文件大小上限（防呆线——simple-mode 仍有效；缺省 100MB）
     */
    private String maxFileSize = "100MB";

    /**
     * 租户总容量缺省（Q8 配额层级第二档——租户级 Store 配置行优先）
     */
    private String maxTenantBytes = "10GB";

    /**
     * 扩展名白名单（逗号分隔小写——空=不限制[危险黑名单仍生效]）
     */
    private List<String> allowedTypes = new ArrayList<>();

    /**
     * 危险扩展名黑名单（内容嗅探兜底——黑名单恒生效不可配置关闭）
     */
    private List<String> dangerousTypes = new ArrayList<>(List.of(
            "jsp", "jspx", "php", "asp", "aspx", "exe", "bat", "cmd", "sh",
            "html", "htm", "js", "vue", "svg", "jar", "war", "dll", "so"));

    /**
     * 预签名 TTL 缺省（Q6——5 分钟；上限 1 小时钳制）
     */
    private Duration presignedUrlTtl = Duration.ofMinutes(5);

    /**
     * local 预签名 HMAC 密钥（34 号批 2——多实例共享验签：集群部署各实例
     * 配同值，A 实例签的链接 B 实例验得过；缺省空=进程级随机[单实例行为
     * 不变]。配置后 31 号记录项"多实例密钥不一致"边界消除）
     */
    private String presignHmacSecret = "";

    /**
     * 删除宽限期（Q5-Ext 三段式段 2——7 天回收站语义）
     */
    private Duration deleteGracePeriod = Duration.ofDays(7);

    /**
     * 分片会话段（Q7）
     */
    private Multipart multipart = new Multipart();

    /**
     * 审计段（Q9）
     */
    private Audit audit = new Audit();

    /**
     * 本地存储根路径（StorageConfig 缺省时的 local basePath）
     */
    private String localStoragePath = "./data/file";

    /**
     * 分片段。
     */
    @Data
    public static class Multipart {

        /**
         * ACTIVE 会话失联回收窗（Q7——30 分钟无 uploadPart）
         */
        private Duration activeTimeout = Duration.ofMinutes(30);

        /**
         * PAUSED 会话保留期（Q7——用户显式暂停的 7 天保留）
         */
        private Duration pausedRetention = Duration.ofDays(7);

        /**
         * 分片上限（单文件最多片数）
         */
        private int maxParts = 10000;
    }

    /**
     * 审计段。
     */
    @Data
    public static class Audit {

        /**
         * 审计总开关（false=全部跳过——Q8 极简档也可关）
         */
        private boolean enabled = true;

        /**
         * 记审计的文件类型集（Q9——空=非命中全记[缺省行为]）
         */
        private List<String> auditTypes = new ArrayList<>();

        /**
         * 免审计的文件类型集（Q9——免名单优先于记名单：免审计是显式信任声明）
         */
        private List<String> auditExemptTypes = new ArrayList<>();

        /**
         * PREVIEW 意图审计（Q9——默认关，强合规场景开）
         */
        private boolean previewAuditEnabled = false;

        /**
         * 下载日志留存期（物理清理）
         */
        private Duration retention = Duration.ofDays(180);
    }
}

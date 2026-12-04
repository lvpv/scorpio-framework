package com.lvpb.scorpio.framework.auth.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * auth 配置面。
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Data
@ConfigurationProperties(prefix = "scorpio.auth")
public class ScorpioAuthProperties {

    /**
     * 全局登录检查；true=SaInterceptor 对非白名单、非 {@code @SaIgnore} 路径
     * {@code checkLogin}（官方推荐，注解可跳过）；false=仅 {@code @SaCheck*} 注解鉴权。
     *
     * <p>ApiKey 接口请用 {@code @SaCheckApiKey}，不要与 {@code @SaCheckPermission} 混用
     * （ApiKey 不建立 Stp 会话）。</p>
     */
    private boolean globalCheck = true;

    /**
     * 全局登录白名单（Ant）；另合并内置路径与 {@code ExcludePathContributor}。
     */
    private List<String> excludeUrls = new ArrayList<>();

    /**
     * 权限来源：session=登录预载 Account-Session；provider=每次查 AuthProvider。
     */
    private PermissionSource permissionSource = PermissionSource.session;

    /**
     * 设备超时矩阵（key=ClientType.name()）。
     */
    private Map<String, DeviceTimeout> timeout = new HashMap<>();

    /**
     * 设备超时。
     */
    @Data
    public static class DeviceTimeout {
        /** token 总有效期秒；-1=跟全局 */
        private long session = -1;
        /** 无操作冻结秒；-1=跟全局 */
        private long active = -1;
    }

    /**
     * 权限来源。
     */
    public enum PermissionSource {
        /** 登录预载 Session */
        session,
        /** 鉴权时查 SPI */
        provider
    }
}

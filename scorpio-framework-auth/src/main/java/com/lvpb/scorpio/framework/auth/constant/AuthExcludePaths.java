package com.lvpb.scorpio.framework.auth.constant;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局登录校验的内置放行路径。
 *
 * <p>五类内置（先于登录可达）：OAuth2 协议端点 / SSO 协议端点 / 容器与错误页 /
 * 文档路径（doc 联动——scorpio.web.doc.enabled=true 时放行，
 * 生产关闭后回到保护范围）/ 监控探活。业务 exclude-urls 追加。</p>
 *
 * <p>登录入口如果也要求登录，协议流程会死锁。OAuth2 与 SSO 的标准路径因此放行，
 * 与对应模块是否在 classpath 无关。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class AuthExcludePaths {

    private AuthExcludePaths() {
    }

    /**
     * OAuth2 协议端点（RFC 6749/7009——登录入口自身要求登录=死锁）
     */
    private static final String[] OAUTH2_PATHS = {"/oauth2/**"};

    /**
     * SSO 协议端点（STS 四端点 auth/doLogin/signout/pushS + login/logout/pushC/logoutCall
     * 与 /oauth2/** 同源原则；跨模块收录：auth 编译期不依赖 sso，但路径为公开协议标准）
     */
    private static final String[] SSO_PATHS = {"/sso/**"};

    /**
     * 文件公开前缀与短票旁路（稳定 {@code /file/{fileId}/content} 仍要登录）。
     */
    private static final String[] FILE_PUBLIC_PATHS = {"/file/public/**", "/file/content"};

    /**
     * 容器与错误页（Spring 错误转发 + 浏览器默认请求）
     */
    private static final String[] CONTAINER_PATHS = {"/error", "/favicon.ico"};

    /**
     * 文档路径。{@code doc.enabled=true} 时放行，关闭后仍要登录。
     */
    private static final String[] DOC_PATHS = {
            "/doc.html", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/webjars/**"
    };

    /**
     * 监控探活
     */
    private static final String[] ACTUATOR_PATHS = {"/actuator/health"};

    /**
     * 获取全部内置白名单。
     *
     * @return 内置路径清单
     */
    public static List<String> getBuiltinPaths() {
        List<String> paths = new ArrayList<>();
        paths.addAll(List.of(OAUTH2_PATHS));
        paths.addAll(List.of(SSO_PATHS));
        paths.addAll(List.of(FILE_PUBLIC_PATHS));
        paths.addAll(List.of(CONTAINER_PATHS));
        paths.addAll(List.of(ACTUATOR_PATHS));
        return paths;
    }

    /**
     * 获取文档路径（仅 doc.enabled=true 时返回——由装配类按配置注入）。
     *
     * @return 文档路径清单
     */
    public static List<String> getDocPaths() {
        return List.of(DOC_PATHS);
    }
}

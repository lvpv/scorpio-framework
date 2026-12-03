package com.lvpb.scorpio.framework.oauth.endpoint;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.dev33.satoken.oauth2.template.SaOAuth2Util;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * OAuth2 / OIDC userinfo（Sa-Token 1.46 协议分发无内置该路径，H5 测试页默认打
 * {@code /oauth2/userinfo}——不实现则恒返回 {@code not handle}）。
 *
 * <p>凭 access_token（Query 或 Bearer）解析用户，返回昵称等声明；与会话互通令牌兼容。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@RestController
public class OAuth2UserinfoEndpoint {

    private final @Nullable AuthProvider authProvider;

    /**
     * @param authProvider 用户 SPI（可空——仅回 loginId/sub）
     */
    public OAuth2UserinfoEndpoint(@Nullable AuthProvider authProvider) {
        this.authProvider = authProvider;
    }

    /**
     * 用 access_token 换用户资料。
     *
     * @param request 请求（access_token 或 Authorization）
     * @return OIDC 风格声明
     */
    @RequestMapping(value = "/oauth2/userinfo", method = {RequestMethod.GET, RequestMethod.POST})
    public Map<String, Object> userinfo(@NonNull HttpServletRequest request) {
        String accessToken = resolveAccessToken(request);
        Object loginId = resolveLoginId(accessToken);
        Long userId = CompositeLoginId.parseUserIdSafely(String.valueOf(loginId));
        if (ObjectUtil.isNull(userId)) {
            try {
                userId = Long.valueOf(String.valueOf(loginId));
            } catch (NumberFormatException ex) {
                throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "access_token 用户无效");
            }
        }
        String username = String.valueOf(userId);
        if (ObjectUtil.isNotNull(authProvider)) {
            AuthUser user = authProvider.findByUserId(userId);
            if (ObjectUtil.isNotNull(user) && StrUtil.isNotBlank(user.username())) {
                username = user.username();
            }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sub", String.valueOf(userId));
        body.put("openid", String.valueOf(loginId));
        body.put("preferred_username", username);
        body.put("name", username);
        body.put("nickname", username);
        // 示例库无头像/性别字段，先占位方便 H5 对照
        body.put("avatar", "");
        body.put("gender", "");
        return body;
    }

    private static Object resolveLoginId(String accessToken) {
        try {
            SaOAuth2Util.checkAccessToken(accessToken);
            Object loginId = SaOAuth2Util.getLoginIdByAccessToken(accessToken);
            if (ObjectUtil.isNotNull(loginId)) {
                return loginId;
            }
        } catch (SaOAuth2Exception | IllegalArgumentException ignored) {
            // 会话互通：access_token 可能就是 satoken，再走会话解析
        }
        try {
            Object loginId = StpUtil.getLoginIdByToken(accessToken);
            if (ObjectUtil.isNotNull(loginId)) {
                return loginId;
            }
        } catch (RuntimeException ignored) {
            // fall through
        }
        throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "access_token 无效或已过期");
    }

    private static String resolveAccessToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (StrUtil.isNotBlank(header) && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return header.substring(7).trim();
        }
        String query = request.getParameter("access_token");
        if (StrUtil.isNotBlank(query)) {
            return query.trim();
        }
        throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "缺少 access_token");
    }
}

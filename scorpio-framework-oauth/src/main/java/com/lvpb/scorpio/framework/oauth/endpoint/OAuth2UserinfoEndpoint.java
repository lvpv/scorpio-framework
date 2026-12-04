package com.lvpb.scorpio.framework.oauth.endpoint;

import cn.dev33.satoken.oauth2.exception.SaOAuth2Exception;
import cn.dev33.satoken.oauth2.template.SaOAuth2Util;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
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
 * {@code /oauth2/userinfo}（Sa-Token 1.46 无内置分发）。
 *
 * @author lvpb
 * @since 2026-12-03
 */
@RestController
public class OAuth2UserinfoEndpoint {

    private final @Nullable AuthProvider authProvider;

    public OAuth2UserinfoEndpoint(@Nullable AuthProvider authProvider) {
        this.authProvider = authProvider;
    }

    @RequestMapping(value = "/oauth2/userinfo", method = {RequestMethod.GET, RequestMethod.POST})
    public Map<String, Object> userinfo(@NonNull HttpServletRequest request) {
        String accessToken = resolveAccessToken(request);
        Object loginId = resolveLoginId(accessToken);
        Long userId;
        try {
            userId = Long.valueOf(String.valueOf(loginId));
        } catch (NumberFormatException ex) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "access_token 用户无效");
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
        return body;
    }

    private static Object resolveLoginId(String accessToken) {
        try {
            Object loginId = SaOAuth2Util.getLoginIdByAccessToken(accessToken);
            if (ObjectUtil.isNotNull(loginId)) {
                return loginId;
            }
        } catch (SaOAuth2Exception ignored) {
            // 会话互通：access_token 即 Stp token
        }
        Object loginId = StpUtil.getLoginIdByToken(accessToken);
        if (ObjectUtil.isNull(loginId)) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "access_token 无效");
        }
        return loginId;
    }

    private static String resolveAccessToken(HttpServletRequest request) {
        String q = request.getParameter("access_token");
        if (StrUtil.isNotBlank(q)) {
            return q.trim();
        }
        String auth = request.getHeader("Authorization");
        if (StrUtil.isNotBlank(auth)) {
            String value = auth.trim();
            if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
                return value.substring(7).trim();
            }
            return value;
        }
        throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "缺少 access_token");
    }
}

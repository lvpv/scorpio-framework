package com.lvpb.scorpio.framework.oauth.session;

import com.lvpb.scorpio.framework.auth.session.AttrValues;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * AT/RT {@code extraData} 类型约定；取值门闩复用 {@link AttrValues}。
 *
 * <ul>
 *   <li>{@code username} / {@code clientId} → {@link String}
 *   <li>{@code tenantId} / {@code userId} → {@link Long}（允许 {@link Number}）
 *   <li>{@code rememberMe} → {@link Boolean}
 * </ul>
 *
 * <p>表单 {@code remember_me} 仅认字面量 {@code true}（{@link Boolean#parseBoolean}）。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
public final class OauthTokenExtra {

    private OauthTokenExtra() {
    }

    /**
     * 解析表单 {@code remember_me}；仅 {@code true} 为真。
     *
     * @param raw 表单原始值
     * @return 是否记住我
     */
    public static boolean rememberMeParam(@Nullable String raw) {
        return Boolean.parseBoolean((Objects.isNull(raw) ? null : raw.trim()));
    }

    /**
     * 写入 username。
     *
     * @param extra    AT/RT extraData
     * @param username 登录名；空白则跳过
     */
    public static void putUsername(@NonNull Map<String, Object> extra, @Nullable String username) {
        if ((StringUtils.hasText(username))) {
            extra.put(OauthConstants.Field.USERNAME, username.trim());
        }
    }

    /**
     * 写入 tenantId。
     *
     * @param extra    AT/RT extraData
     * @param tenantId 租户 ID；{@code null} 则跳过
     */
    public static void putTenantId(@NonNull Map<String, Object> extra, @Nullable Long tenantId) {
        if (Objects.nonNull(tenantId)) {
            extra.put(OauthConstants.Field.TENANT_ID, tenantId);
        }
    }

    /**
     * 写入 userId。
     *
     * @param extra  AT/RT extraData
     * @param userId 用户 ID；{@code null} 则跳过
     */
    public static void putUserId(@NonNull Map<String, Object> extra, @Nullable Long userId) {
        if (Objects.nonNull(userId)) {
            extra.put(OauthConstants.Field.USER_ID, userId);
        }
    }

    /**
     * 写入 clientId。
     *
     * @param extra    AT/RT extraData
     * @param clientId 客户端 ID；空白则跳过
     */
    public static void putClientId(@NonNull Map<String, Object> extra, @Nullable String clientId) {
        if ((StringUtils.hasText(clientId))) {
            extra.put(OauthConstants.Field.CLIENT_ID, clientId.trim());
        }
    }

    /**
     * 写入 rememberMe（{@link Boolean}）。
     *
     * @param extra      AT/RT extraData
     * @param rememberMe 是否记住我
     */
    public static void putRememberMe(@NonNull Map<String, Object> extra, boolean rememberMe) {
        extra.put(OauthConstants.Field.REMEMBER_ME, rememberMe);
    }

    /**
     * 写入 loginIp。
     *
     * @param extra   AT/RT extraData
     * @param loginIp 登录 IP；空白则跳过
     */
    public static void putLoginIp(@NonNull Map<String, Object> extra, @Nullable String loginIp) {
        if ((StringUtils.hasText(loginIp))) {
            extra.put(OauthConstants.Field.LOGIN_IP, loginIp.trim());
        }
    }

    /**
     * 写入 loginTime（epoch millis）。
     *
     * @param extra     AT/RT extraData
     * @param loginTime 登录时间；{@code null} 则跳过
     */
    public static void putLoginTime(@NonNull Map<String, Object> extra, @Nullable Long loginTime) {
        if (Objects.nonNull(loginTime)) {
            extra.put(OauthConstants.Field.LOGIN_TIME, loginTime);
        }
    }

    /**
     * 读取 username。
     *
     * @param extra AT/RT extraData
     * @return username；缺省为 {@code null}
     */
    @Nullable
    public static String username(@NonNull Map<String, Object> extra) {
        return AttrValues.asString(extra.get(OauthConstants.Field.USERNAME), OauthConstants.Field.USERNAME);
    }

    /**
     * 读取 tenantId。
     *
     * @param extra AT/RT extraData
     * @return tenantId；缺省为 {@code null}
     */
    @Nullable
    public static Long tenantId(@NonNull Map<String, Object> extra) {
        return AttrValues.asLong(extra.get(OauthConstants.Field.TENANT_ID), OauthConstants.Field.TENANT_ID);
    }

    /**
     * 读取 userId。
     *
     * @param extra AT/RT extraData
     * @return userId；缺省为 {@code null}
     */
    @Nullable
    public static Long userId(@NonNull Map<String, Object> extra) {
        return AttrValues.asLong(extra.get(OauthConstants.Field.USER_ID), OauthConstants.Field.USER_ID);
    }

    /**
     * 读取 clientId。
     *
     * @param extra AT/RT extraData
     * @return clientId；缺省为 {@code null}
     */
    @Nullable
    public static String clientId(@NonNull Map<String, Object> extra) {
        return AttrValues.asString(extra.get(OauthConstants.Field.CLIENT_ID), OauthConstants.Field.CLIENT_ID);
    }

    /**
     * 读取 rememberMe；缺省为 {@code false}。
     *
     * @param extra AT/RT extraData
     * @return rememberMe
     */
    public static boolean rememberMe(@NonNull Map<String, Object> extra) {
        return AttrValues.asBoolean(
                extra.get(OauthConstants.Field.REMEMBER_ME), OauthConstants.Field.REMEMBER_ME);
    }

    /**
     * 读取 loginIp。
     *
     * @param extra AT/RT extraData
     * @return loginIp；缺省为 {@code null}
     */
    @Nullable
    public static String loginIp(@NonNull Map<String, Object> extra) {
        return AttrValues.asString(extra.get(OauthConstants.Field.LOGIN_IP), OauthConstants.Field.LOGIN_IP);
    }

    /**
     * 读取 loginTime（epoch millis）。
     *
     * @param extra AT/RT extraData
     * @return loginTime；缺省为 {@code null}
     */
    @Nullable
    public static Long loginTime(@NonNull Map<String, Object> extra) {
        return AttrValues.asLong(extra.get(OauthConstants.Field.LOGIN_TIME), OauthConstants.Field.LOGIN_TIME);
    }
}

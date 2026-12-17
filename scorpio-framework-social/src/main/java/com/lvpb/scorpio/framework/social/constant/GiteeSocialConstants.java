package com.lvpb.scorpio.framework.social.constant;

/**
 * 码云 Gitee 社交对接常量。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public final class GiteeSocialConstants {

    /** 默认授权页 */
    public static final String DEFAULT_AUTHORIZE_URL = "https://gitee.com/oauth/authorize";

    /** 默认换 token */
    public static final String DEFAULT_TOKEN_URL = "https://gitee.com/oauth/token";

    /** 默认用户信息 */
    public static final String DEFAULT_USERINFO_URL = "https://gitee.com/api/v5/user";

    private GiteeSocialConstants() {
    }

    /** 用户信息响应字段。 */
    public static final class User {

        /** 固定取值 {@code avatar_url}。 */
        public static final String AVATAR_URL = "avatar_url";

        private User() {
        }
    }
}

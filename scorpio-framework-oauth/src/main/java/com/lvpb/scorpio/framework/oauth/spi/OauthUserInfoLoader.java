package com.lvpb.scorpio.framework.oauth.spi;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 开放协议 {@code /oauth2/userinfo} 声明加载。
 *
 * @author lvpb
 * @since 2026-12-09
 */
public interface OauthUserInfoLoader {

    /**
     * @param userId 用户主键
     * @param scopes 令牌 scope
     * @return 声明 map，可空
     */
    @Nullable
    Map<String, Object> load(long userId, @NonNull List<String> scopes);
}

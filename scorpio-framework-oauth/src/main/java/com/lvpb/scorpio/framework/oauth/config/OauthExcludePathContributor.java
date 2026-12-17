package com.lvpb.scorpio.framework.oauth.config;

import com.lvpb.scorpio.framework.auth.spi.path.ExcludePathContributor;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import java.util.List;

/**
 * OIDC Discovery 免登录（{@code /oauth2/**} 已在 auth 内置白名单）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class OauthExcludePathContributor implements ExcludePathContributor {

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 结果集合
     */
    @Override
    public List<String> excludePaths() {
        return List.of(OauthConstants.Path.DISCOVERY);
    }
}

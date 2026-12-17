package com.lvpb.scorpio.framework.sso.core;

import cn.dev33.satoken.sso.config.SaSsoClientConfig;
import cn.dev33.satoken.sso.config.SaSsoClientModel;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * SSO Client 开箱契约与 signout 闸门判定（纯函数，便于单测）。
 *
 * @author lvpb
 * @since 2026-12-11
 */
public final class SsoClientContract {

    private SsoClientContract() {
    }

    /**
     * 校验 Client 模式二/三契约。
     *
     * @param cfg          官方 Client 配置
     * @param daoClassName 当前 SaTokenDao 类名
     * @throws IllegalStateException 契约不满足
     */
    public static void validateMode(@NonNull SaSsoClientConfig cfg, @Nullable String daoClassName) {
        if ((!StringUtils.hasText((cfg.getServerUrl())))) {
            throw new IllegalStateException(
                    "SSO Client 开箱契约：须配置 sa-token.sso-client.server-url（认证中心地址）");
        }
        if (Boolean.TRUE.equals(cfg.getIsHttp())) {
            if ((!StringUtils.hasText((cfg.getSecretKey())))) {
                throw new IllegalStateException(
                        "SSO 模式三（is-http=true）：须配置 sa-token.sso-client.secret-key，"
                                + "且与认证中心 sa-token.sso-server.secret-key 一致——"
                                + "否则运行期 checkTicket 会报「秘钥不可为空」");
            }
            return;
        }
        String dao = !StringUtils.hasText(daoClassName) ? "" : daoClassName;
        if (dao.contains("SaTokenDaoDefault") || dao.contains("Memory")) {
            throw new IllegalStateException(
                    "SSO 模式二（is-http=false）：须与认证中心共享 Redis（引入 scorpio-framework-cache 提供 RedissonClient；auth 已传递 sa-token-redisson 插件），"
                            + "当前 Dao=" + dao + " 无法跨应用校验 ticket");
        }
    }

    /**
     * 接入方 {@code isSlo=false} 时跳过中心注销。
     *
     * @param model 注册表模型；可空视为不跳过（走官方）
     * @return true=跳过中心 logout / logoutCall 广播
     */
    public static boolean skipCenterLogout(@Nullable SaSsoClientModel model) {
        return Objects.nonNull((model)) && Boolean.FALSE.equals(model.getIsSlo());
    }
}

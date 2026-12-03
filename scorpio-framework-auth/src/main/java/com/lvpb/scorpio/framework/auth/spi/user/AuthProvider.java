package com.lvpb.scorpio.framework.auth.spi.user;

import cn.hutool.core.util.ObjectUtil;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 认证数据提供者 SPI（17 号规格 Q-A03①——恒必需红线）
 *
 * <p>06 号安全红线：<b>必需 SPI 无默认，启动失败</b>——auth 模块不提供内存用户兜底。
 * 业务实现用户/权限/社交绑定的数据查询（存储结构自由，实现侧自缓存）。</p>
 *
 * <p>审计钩子（Q-A04 增补）：onLoginSuccess/onLoginFailure——
 * ip/userAgent/grantType 审计载荷，业务订阅式记录登录日志。</p>
 *
 * @author lvpb
 */
public interface AuthProvider {

    /**
     * 按登录名查询用户（登录校验用——热路径，只查最小集）。
     *
     * @param username 登录名
     * @return 用户信息；不存在返回 null
     */
    @Nullable
    AuthUser findByUsername(String username);

    /**
     * 按手机号查询用户（sms_code 登录链路——17 号 SPI 面补全，2026-10-31
     * example-auth 实测回填：原策略复用 findByUsername(phone) 语义错位，
     * 手机号永查不到）。业务支持短信登录时实现；默认 null（不支持 SMS 登录）。
     *
     * @param phone 手机号
     * @return 用户信息；未注册返回 null
     */
    default @Nullable AuthUser findByPhone(String phone) {
        return null;
    }

    /**
     * 查询用户权限集（注解鉴权 @SaCheckPermission 数据源）。
     *
     * @param userId 用户 ID
     * @return 权限码集合（永不为 null——空集表示无权限）
     */
    Set<String> findPermissions(Long userId);

    /**
     * 查询用户角色集（@SaCheckRole 数据源）。
     *
     * @param userId 用户 ID
     * @return 角色码集合（永不为 null）
     */
    Set<String> findRoles(Long userId);

    /**
     * 按社交平台凭证查询绑定用户（social 登录链路——17 号 Q-O06 补全）。
     *
     * @param platform 平台标识（DINGTALK/WECHAT/FEISHU/GITEE...）
     * @param openId   平台用户唯一标识
     * @return 绑定的用户信息；未绑定返回 null（登录链路抛 SOCIAL_NOT_BOUND 引导注册）
     */
    @Nullable
    AuthUser findUserBySocial(String platform, String openId);

    /**
     * 按用户 ID 查询用户（qr_code 扫码登录链路——2026-11-01 新增，
     * CONFIRMED 票据消费后反查确认者）。
     *
     * <p><b>启用扫码登录的业务必须覆写</b>（默认恒 null——策略层按 UNAUTHORIZED
     * 拒绝；与 findByPhone 同 default 模式：未启用扫码的实现零改动）。</p>
     *
     * @param userId 用户 ID（扫码确认者）
     * @return 用户信息；不存在返回 null
     */
    default @Nullable AuthUser findByUserId(Long userId) {
        return null;
    }

    /**
     * 登录成功审计钩子（业务记录登录日志——ip/userAgent 审计载荷）。
     *
     * @param userId    用户 ID
     * @param grantType 登录方式（password/sms_code/social...）
     * @param ip        登录来源 IP
     * @param userAgent 请求 UA
     */
    default void onLoginSuccess(Long userId, String grantType, String ip, String userAgent) {
    }

    /**
     * 登录失败审计钩子。
     *
     * @param username  尝试的登录名
     * @param grantType 登录方式
     * @param ip        来源 IP
     * @param userAgent 请求 UA
     */
    default void onLoginFailure(String username, String grantType, String ip, String userAgent) {
    }

    /**
     * 账号封禁剩余秒（权限桥 {@code StpInterface#isDisabled} 持久化兜底）。
     *
     * <p>默认：{@link #findByUserId} + {@link AuthUser#isDisabled()}——整账号禁用视为永久封禁
     * （返回 -1）；未禁用或查不到返回 null。分类/阶梯封禁由业务覆写本方法。</p>
     *
     * @param userId  用户 ID
     * @param service 业务标识（官方 service；整账号场景可忽略）
     * @return null=未封禁；-1=永久；&gt;0=剩余秒
     */
    default @Nullable Long findDisableRemainSeconds(Long userId, @Nullable String service) {
        AuthUser user = findByUserId(userId);
        if (ObjectUtil.isNull(user)) {
            return null;
        }
        return user.isDisabled() ? -1L : null;
    }
}

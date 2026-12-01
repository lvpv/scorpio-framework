package com.lvpb.scorpio.framework.auth.session;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 复合 loginId 工具（17 号规格 Q-A04①——多租户会话域的编码协议）
 *
 * <p><b>恒双段编码</b> {@code "{tenantId}-{userId}"}——格式永不漂移（格式恒定优于
 * 条件格式：解析层零分支、SSO 传 id 语义稳定）。无租户系统由门面用平台租户 1
 * 兜底（与 16 号 Q-T02 单租户数据域天然对齐——登录域与数据域一致）。</p>
 *
 * <p>设计意义（Q-A04① 推演）：</p>
 * <ul>
 *   <li>用户-租户多对多：同一用户登录不同租户 = 不同复合 id = 独立 token/Session；</li>
 *   <li>切换租户 = logout 旧域 + login 新域 = 新 token（旧 token 立即失效——
 *       无跨租户 token 泄漏窗口）；</li>
 *   <li>同端互斥天然按 (租户×用户×设备) 三元组；</li>
 *   <li>kickout 精准打击不影响其他租户会话。</li>
 * </ul>
 *
 * <p><b>纪律</b>：业务禁止裸用 StpUtil.login（会破坏编码）——复合 id 的构造/解析
 * 全部内聚本工具与框架桥内（ArchUnit：业务包禁 StpUtil 静态调用——17 号三面分治
 * 的命令面强制）。</p>
 *
 * @author lvpb
 */
public final class CompositeLoginId {

    private static final String SEPARATOR = "-";

    private CompositeLoginId() {
    }

    /**
     * 构造复合 loginId（租户段空值由平台租户兜底）。
     *
     * @param tenantId 租户 ID（可空——空取 PLATFORM_TENANT_ID）
     * @param userId   用户 ID（非 null）
     * @return 复合 loginId "tenantId-userId"
     */
    public static String build(@Nullable Long tenantId, @NonNull Long userId) {
        Long safeTenant = ObjectUtil.defaultIfNull(tenantId, CommonConstants.PLATFORM_TENANT_ID);
        return safeTenant + SEPARATOR + userId;
    }

    /**
     * 解析 userId 段（StpInterface 权限桥等框架内部使用）。
     *
     * @param loginId 复合 loginId（非 null）
     * @return userId；格式非法抛 IllegalArgumentException（编码协议被破坏=系统级错误不吞）
     */
    public static Long parseUserId(String loginId) {
        String[] parts = split(loginId);
        return Long.valueOf(parts[1]);
    }

    /**
     * 解析 tenantId 段。
     *
     * @param loginId 复合 loginId
     * @return tenantId（无租户系统为平台租户 1）
     */
    public static Long parseTenantId(String loginId) {
        String[] parts = split(loginId);
        return Long.valueOf(parts[0]);
    }

    /**
     * 安全解析 userId（格式异常返回 null——用于日志等非关键场景）。
     *
     * @param loginId 复合 loginId（可空）
     * @return userId；格式非法返回 null
     */
    @Nullable
    public static Long parseUserIdSafely(@Nullable String loginId) {
        if (StrUtil.isBlank(loginId)) {
            return null;
        }
        try {
            return parseUserId(loginId);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 拆分校验（恒双段格式）。
     *
     * @param loginId 复合 loginId
     * @return 两段数组
     */
    private static String[] split(String loginId) {
        String[] parts = loginId.split("-");
        if (parts.length != 2 || StrUtil.isBlank(parts[0]) || StrUtil.isBlank(parts[1])) {
            throw new IllegalArgumentException("复合 loginId 格式非法: " + loginId);
        }
        return parts;
    }
}

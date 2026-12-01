package com.lvpb.scorpio.framework.policy.resolve;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.policy.constant.PolicyConstants;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.policy.model.PolicyOverride;
import com.lvpb.scorpio.framework.policy.model.PolicyState;

/**
 * 覆盖行校验器（26 号 Q4——安全红线写入端硬拦 + 格式校验）
 *
 * <p><b>安全红线</b>（02 号裁决）：通配路径（{@code /**} 或 {@code /*}）不可
 * 将 AUTH 置为 DISABLE——通配改免登录=批量裸奔不可接受。Store 实现的写入路径
 * （add/edit）必须调用 {@link #validate(PolicyOverride)}——框架装配期全量
 * 校验兜底（启动期暴露非法数据）。</p>
 *
 * <p><b>格式校验</b>：路径非空且以 {@code /} 开头；method 为 {@code ALL}
 * （或 null 等价）或合法 HTTP 方法大写。</p>
 *
 * @author lvpb
 */
public final class PolicyOverrideValidator {

    private PolicyOverrideValidator() {
    }

    /**
     * 校验覆盖行（安全红线 + 格式——不合法抛异常；批量场景逐行调用）。
     *
     * <p>完整评审 P2 修正：原 {@code validateAll} 批量方法删除——装配期严格
     * 走 {@code PolicySnapshot.reloadStrict()} 内联循环（逐行包装
     * {@code IllegalStateException} 携行定位），批量入口无消费点即死面。</p>
     *
     * @param override 覆盖行（null 抛 INVALID——Store 返回集含 null 元素是实现缺陷，
     *                 不以 NPE 形态暴露）
     * @throws BusinessException POLICY_OVERRIDE_FORBIDDEN（红线）或 POLICY_OVERRIDE_INVALID（格式/null）
     */
    public static void validate(PolicyOverride override) {
        if (ObjectUtil.isNull(override)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        if (StrUtil.isBlank(override.path()) || !override.path().startsWith("/")) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        String method = StrUtil.isNotBlank(override.method()) ? override.method().toUpperCase() : null;
        if (ObjectUtil.isNotNull(method) && !PolicyConstants.METHOD_ALL.equals(method) && !isValidHttpMethod(method)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        if (isWildcardRoot(override.path()) && override.auth() == PolicyState.DISABLE) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
    }

    private static boolean isWildcardRoot(String path) {
        String normalized = path.endsWith("/") && path.length() > 1
                ? path.substring(0, path.length() - 1)
                : path;
        return PolicyConstants.WILDCARD_ROOT.equals(normalized)
                || PolicyConstants.WILDCARD_ROOT_SHORT.equals(normalized);
    }

    private static boolean isValidHttpMethod(String method) {
        return switch (method) {
            case "GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE" -> true;
            default -> false;
        };
    }
}

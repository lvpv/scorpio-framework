package com.lvpb.scorpio.framework.log.context;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.log.constant.LogConstants;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 审计上下文（39 号 Q6——36 号卡 5.9 请求级 request attribute 形态）。
 *
 * <p><b>业务主动设置前后快照的通道</b>：Service 层在变更前后
 * {@code AuditContext.setBeforeData(old)} / {@code setAfterData(new)}——
 * 切面 finally 读取落日志。请求级作用域（request attribute——天然请求
 * 隔离+请求结束自动回收，免 ThreadLocal 清理）；异步执行前须显式取值
 * 传递（不依赖 ThreadLocal 传播）。只允许可序列化可脱敏数据
 * （@LogMask 标注字段生效）。</p>
 *
 * @author lvpb
 */
public final class AuditContext {

    /**
     * 快照持有体（request attribute 值）
     */
    public static final class Snapshot {
        private String beforeData;
        private String afterData;
        private String diffData;
        private String operationContent;

        /**
         * 前数据。
         *
         * @return 前数据（脱敏快照串）
         */
        public @Nullable String beforeData() {
            return beforeData;
        }

        /**
         * 后数据。
         *
         * @return 后数据
         */
        public @Nullable String afterData() {
            return afterData;
        }

        /**
         * 差异数据。
         *
         * @return 差异
         */
        public @Nullable String diffData() {
            return diffData;
        }

        /**
         * 操作内容（业务自由文本——覆盖注解 desc 的补充位）。
         *
         * @return 内容
         */
        public @Nullable String operationContent() {
            return operationContent;
        }
    }

    private AuditContext() {
    }

    /**
     * 设置前数据（变更前快照——调用方自行序列化脱敏或传 POJO 由切面统一处理）。
     *
     * @param before 前数据（串形态——业务已脱敏；POJO 形态经 LogMasker）
     */
    public static void setBeforeData(String before) {
        snapshot().beforeData = before;
    }

    /**
     * 设置后数据。
     *
     * @param after 后数据
     */
    public static void setAfterData(String after) {
        snapshot().afterData = after;
    }

    /**
     * 设置差异数据（业务算好的 diff——免框架猜差异算法）。
     *
     * @param diff 差异
     */
    public static void setDiffData(String diff) {
        snapshot().diffData = diff;
    }

    /**
     * 设置操作内容（自由文本覆盖位）。
     *
     * @param content 内容
     */
    public static void setOperationContent(String content) {
        snapshot().operationContent = content;
    }

    /**
     * 读取快照（切面 finally 消费——无请求上下文返回 null：Job/MQ 等
     * 非请求线程触发 @OperationLog 时快照通道天然缺席，切面跳过快照记录）。
     *
     * @return 快照（null=未设置或无请求上下文）
     */
    public static @Nullable Snapshot current() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return (Snapshot) attributes.getRequest()
                    .getAttribute(LogConstants.AUDIT_CONTEXT_ATTRIBUTE);
        }
        return null;
    }

    private static Snapshot snapshot() {
        HttpServletRequest request = currentRequest();
        Object existing = request.getAttribute(LogConstants.AUDIT_CONTEXT_ATTRIBUTE);
        if (ObjectUtil.isNotNull(existing)) {
            return (Snapshot) existing;
        }
        Snapshot snapshot = new Snapshot();
        request.setAttribute(LogConstants.AUDIT_CONTEXT_ATTRIBUTE, snapshot);
        return snapshot;
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        throw new IllegalStateException("AuditContext 仅在请求线程可用（异步前请显式取值传递）");
    }
}

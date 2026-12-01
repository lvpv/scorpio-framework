package com.lvpb.scorpio.framework.core.exception;

import java.io.Serial;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 框架机制失败。无 11 位码；由调用方或平台侧决定是否映射为协议结果。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
public class FrameworkException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 机制失败原因 */
    private final FrameworkReason reason;

    /**
     * 以原因构造，消息取 {@link FrameworkReason#message()}。
     *
     * @param reason 机制失败原因
     */
    public FrameworkException(@NonNull FrameworkReason reason) {
        super(reason.message());
        this.reason = reason;
    }

    /**
     * 以原因 + 根因构造。
     *
     * @param reason 机制失败原因
     * @param cause  根因，可为 null
     */
    public FrameworkException(@NonNull FrameworkReason reason, @Nullable Throwable cause) {
        super(reason.message(), cause);
        this.reason = reason;
    }

    /**
     * 以原因 + 自定义消息构造。
     *
     * @param reason  机制失败原因
     * @param message 自定义消息
     */
    public FrameworkException(@NonNull FrameworkReason reason, @NonNull String message) {
        super(message);
        this.reason = reason;
    }

    /**
     * 以原因 + 自定义消息 + 根因构造。
     *
     * @param reason  机制失败原因
     * @param message 自定义消息
     * @param cause   根因，可为 null
     */
    public FrameworkException(@NonNull FrameworkReason reason, @NonNull String message,
            @Nullable Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }
}

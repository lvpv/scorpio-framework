package com.lvpb.scorpio.framework.job.spi;

/**
 * 不可重试异常（确定性失败标记，黑名单制）。
 *
 * <p>业务抛出本异常（或以其为 cause）：框架直败不进退避——配置错误/参数解析
 * 失败等重试必然再失败的形态。业务最懂自己的异常，框架只认标记。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class NonRetriableException extends RuntimeException {

    /**
     * 构造。
     *
     * @param message 失败原因
     */
    public NonRetriableException(String message) {
        super(message);
    }

    /**
     * 构造（带 cause）。
     *
     * @param message 失败原因
     * @param cause   根因
     */
    public NonRetriableException(String message, Throwable cause) {
        super(message, cause);
    }
}

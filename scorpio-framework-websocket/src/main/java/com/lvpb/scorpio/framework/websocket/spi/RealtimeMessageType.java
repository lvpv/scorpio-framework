package com.lvpb.scorpio.framework.websocket.spi;

import java.util.List;
import java.util.Set;

/**
 * 实时消息类型 SPI（业务消息类型的模块注册制）。
 *
 * <p><b>语义</b>：业务模块声明自己推送的消息类型（稳定字符串如
 * "order.status"）——推送侧拦截未注册类型（可盘点：管理端可列出全部
 * 支持类型）。框架内置三类型（auth.kickout/system.notice/task.progress）
 * 无需注册。{@code payload} 敏感字段禁入（密码/Token/完整证件号
 * 推送通道的落日志面广）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface RealtimeMessageType {

    /**
     * 本模块声明的消息类型集。
     *
     * @return 类型清单（稳定字符串）
     */
    List<String> types();

    /**
     * 便捷实现（单类型）。
     *
     * @param type 类型
     * @return SPI 实例
     */
    static RealtimeMessageType of(String type) {
        return () -> List.of(type);
    }

    /**
     * 便捷实现（多类型）。
     *
     * @param types 类型集
     * @return SPI 实例
     */
    static RealtimeMessageType of(String... types) {
        return () -> List.of(types);
    }
}

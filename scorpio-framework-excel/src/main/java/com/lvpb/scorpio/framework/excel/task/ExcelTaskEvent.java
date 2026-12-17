package com.lvpb.scorpio.framework.excel.task;

/**
 * 任务已提交事件。在进程内直接发布，不依赖 mq。
 *
 * <p><b>加速器语义</b>：事件只是让任务"尽快"被认领的加速通道——任务表是
 * 唯一持久化状态源，事件丢失由轮询兜底补认领（双保险：快路径事件+慢路径轮询）。
 * 事件不携带业务载荷（载荷全在任务行——防事件与表状态漂移）。</p>
 *
 * @param tenantId 租户（认领 CAS 的键之一）
 * @param taskId 任务号
 * @author lvpb
 * @since 2026-12-02
 */
public record ExcelTaskEvent(Long tenantId, String taskId) {
}

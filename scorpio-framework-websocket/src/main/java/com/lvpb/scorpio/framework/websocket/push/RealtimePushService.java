package com.lvpb.scorpio.framework.websocket.push;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import cn.hutool.core.util.IdUtil;
import com.lvpb.scorpio.framework.websocket.channel.ChannelKey;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 实时推送服务（36 号 Q10——业务推送的唯一入口，四方法+指标）。
 *
 * <p><b>四方法</b>：pushToUser/pushToRoom/pushToTenant/broadcastPlatform
 * ——全部显式 tenantId（平台广播除外——类型注册制拦截越权）。<b>三计数
 * 指标</b>：delivered/undelivered/slowClosed（推送失败进指标不静默）。
 * <b>event loop 零阻塞</b>：经路由器（本地/Redis）——无阻塞调用。</p>
 *
 * <p><b>类型注册制</b>：框架内置三类型（auth.kickout/system.notice/
 * task.progress）+ RealtimeMessageType SPI 业务注册——未注册类型推送时
 * 抛 WEBSOCKET_TYPE_NOT_REGISTERED（发布侧拦截优于消费侧）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class RealtimePushService {

    private final RealtimeRouter router;
    private final Set<String> registeredTypes;
    private final AtomicLong delivered = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();
    private final ExecutorService pushExecutor;

    /**
     * 构造注入（内聚推送执行器——B 项补齐：RTopic.publish 同步阻塞
     * 占用调用方线程[消息中心渠道适配器从业务消费线程调用时拖累吞吐]，
     * 执行器隔离后业务调用变纯异步投递；守护双线程+有界队列 1000——
     * 满则丢弃计数[best-effort 语义不堆积]）。
     *
     * @param router          路由器（本地/Redis 分级）
     * @param registeredTypes 注册类型集（内置三+SPI 收集）
     */
    public RealtimePushService(RealtimeRouter router, Set<String> registeredTypes) {
        this.router = router;
        this.registeredTypes = ConcurrentHashMap.newKeySet();
        this.registeredTypes.addAll(registeredTypes);
        this.pushExecutor = new ThreadPoolExecutor(2, 2, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(1000),
                runnable -> {
                    Thread thread = new Thread(runnable, "scorpio-ws-push");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.DiscardPolicy() {
                    @Override
                    public void rejectedExecution(Runnable r, ThreadPoolExecutor executor) {
                        dropped.incrementAndGet();
                    }
                });
    }

    /**
     * 推送到用户（全部会话——多端）。
     *
     * @param tenantId 租户（强制）
     * @param userId   用户
     * @param type     消息类型（须注册）
     * @param payload  载荷（敏感字段禁入）
     */
    public void pushToUser(Long tenantId, Long userId, String type, Object payload) {
        requireRegisteredType(type);
        RealtimeFrame frame = RealtimeFrame.message(type,
                ChannelKey.user(tenantId, userId).raw(), IdUtil.fastSimpleUUID(), payload);
        dispatch(() -> router.routeToSession(tenantId, userId, null, frame));
    }

    /**
     * 推送到房间。
     *
     * @param tenantId 租户
     * @param roomId   房间
     * @param type     消息类型
     * @param payload  载荷
     */
    public void pushToRoom(Long tenantId, String roomId, String type, Object payload) {
        requireRegisteredType(type);
        RealtimeFrame frame = RealtimeFrame.message(type,
                ChannelKey.room(tenantId, roomId).raw(), IdUtil.fastSimpleUUID(), payload);
        dispatch(() -> router.routeToChannel(frame.channel(), frame));
    }

    /**
     * 推送到租户（租户广播）。
     *
     * @param tenantId 租户
     * @param type     消息类型
     * @param payload  载荷
     */
    public void pushToTenant(Long tenantId, String type, Object payload) {
        requireRegisteredType(type);
        RealtimeFrame frame = RealtimeFrame.message(type,
                ChannelKey.tenant(tenantId).raw(), IdUtil.fastSimpleUUID(), payload);
        dispatch(() -> router.routeToChannel(frame.channel(), frame));
    }

    /**
     * 平台广播（仅平台管理员/系统事件——订阅侧 PLATFORM 频道权限拦截）。
     *
     * @param type    消息类型
     * @param payload 载荷
     */
    public void broadcastPlatform(String type, Object payload) {
        requireRegisteredType(type);
        RealtimeFrame frame = RealtimeFrame.message(type,
                ChannelKey.platform().raw(), IdUtil.fastSimpleUUID(), payload);
        dispatch(() -> router.routeToChannel(frame.channel(), frame));
    }

    /**
     * 指标（自知与运维）。
     *
     * <p><b>诚实化说明</b>（P1-4 评审修复）：路由 best-effort 语义下"未送达"
     * 不可知（发布方无法感知目标会话是否存在——本地 miss 可能是跨节点命中）
     * ——跨节点的送达观测归路由层日志/指标，未来若引入回执 ACK 再开。
     * B 项补齐后新增 dropped（执行器队列满丢弃计数——背压观测）。</p>
     *
     * @return 指标描述（delivered 投递计数+dropped 丢弃+路由形态）
     */
    public String stats() {
        return "delivered=" + delivered.get() + " dropped=" + dropped.get()
                + " router=" + router.mode();
    }

    /**
     * 类型注册（SPI 收集后装配层调用；运行期注册表开放追加——类型集
     * 非安全面[频道授权才是]，追加无风险）。
     *
     * @param types 类型集
     */
    public void registerTypes(java.util.Collection<String> types) {
        registeredTypes.addAll(types);
    }

    private void requireRegisteredType(String type) {
        if (!registeredTypes.contains(type)) {
            throw new BusinessException(
                    CoreExceptionCode.INVALID_PARAM, "未注册类型: " + type, null);
        }
    }

    /**
     * 异步投递（执行器隔离——业务调用变纯异步；路由异常在执行器线程内
     * 兜底记日志不外抛[投递已异步，异常无法回传调用方]）。
     *
     * @param task 路由任务
     */
    private void dispatch(Runnable task) {
        try {
            pushExecutor.execute(() -> {
                try {
                    task.run();
                    delivered.incrementAndGet();
                } catch (Exception e) {
                    // 41 号遗留⑥（三A-P2）：pushService Error 兜底——推送路由异常
                    // 原仅 WARN 单行（与背压丢弃同级），但网络/序列化等非预期故障
                    // 需要堆栈定位（丢弃是结果，故障面要可诊断）。Error 级+堆栈。
                    log.error("[scorpio][websocket] 推送路由异常（丢弃）", e);
                }
            });
        } catch (RejectedExecutionException e) {
            dropped.incrementAndGet();
        }
    }

    /**
     * 停机（装配层 SmartLifecycle 停机时调——执行器优雅关闭）。
     */
    public void shutdown() {
        pushExecutor.shutdown();
    }
}

package com.lvpb.scorpio.framework.websocket.session;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import com.lvpb.scorpio.framework.websocket.protocol.FrameCodec;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 实时会话（36 号——连接的会话态载体）。
 *
 * <p>sessionId → Channel 绑定 + 订阅频道集 + 最后活动时间。推送定向的
 * 本地锚点（路由器/推送服务的投递目标）。非线程安全字段的变更均在
 * event loop 内（单连接单 event loop 纪律）。</p>
 *
 * @param sessionId 会话标识
 * @param principal 会话主体（认证后设置）
 * @author lvpb
 */
public final class RealtimeSession {

    private final String sessionId;
    private final Channel channel;
    private volatile @Nullable RealtimePrincipal principal;
    private final Set<String> channels = new CopyOnWriteArraySet<>();
    private volatile long lastActivity = System.currentTimeMillis();

    /**
     * 构造（认证前——principal 后置）。
     *
     * @param sessionId 会话标识
     * @param channel   Netty 通道
     */
    public RealtimeSession(String sessionId, Channel channel) {
        this.sessionId = sessionId;
        this.channel = channel;
    }

    /**
     * 会话标识。
     *
     * @return sessionId
     */
    public String sessionId() {
        return sessionId;
    }

    /**
     * Netty 通道。
     *
     * @return channel
     */
    public Channel channel() {
        return channel;
    }

    /**
     * 主体（认证前 null）。
     *
     * @return principal
     */
    public @Nullable RealtimePrincipal principal() {
        return principal;
    }

    /**
     * 认证成功后设置主体。
     *
     * @param principal 主体
     */
    public void authorize(RealtimePrincipal principal) {
        this.principal = principal;
    }

    /**
     * 是否已认证。
     *
     * @return true 已认证
     */
    public boolean isAuthenticated() {
        return ObjectUtil.isNotNull(principal);
    }

    /**
     * 订阅频道（去重——幂等）。
     *
     * @param channelKey 频道 key
     * @return true 新订阅（false=已订阅）
     */
    public boolean subscribe(String channelKey) {
        touch();
        return channels.add(channelKey);
    }

    /**
     * 退订频道。
     *
     * @param channelKey 频道 key
     * @return true 已退订（false=未订阅）
     */
    public boolean unsubscribe(String channelKey) {
        touch();
        return channels.remove(channelKey);
    }

    /**
     * 订阅频道集（只读）。
     *
     * @return 频道集
     */
    public Set<String> channels() {
        return Collections.unmodifiableSet(channels);
    }

    /**
     * 发送帧（event loop 调度——跨线程安全）。
     *
     * @param frame 实时帧
     */
    public void send(RealtimeFrame frame) {
        if (channel.isActive()) {
            channel.writeAndFlush(FrameCodec.encode(frame));
        }
    }

    /**
     * 活动时间戳。
     *
     * @return 毫秒
     */
    public long lastActivity() {
        return lastActivity;
    }

    /**
     * 刷新活动时间（收到任意帧时）。
     */
    public void touch() {
        this.lastActivity = System.currentTimeMillis();
    }

    /**
     * 关闭连接（P1-3 修复：先发 CloseWebSocketFrame 再关——关闭码进入
     * 浏览器 CloseEvent.code[客户端可分支处理 4401/4408/4429 语义]，
     * 原 channel.close() 直关使码恒 1006/1000 丢失语义）。
     *
     * @param closeCode 关闭码
     * @param reason    原因
     */
    public void close(int closeCode, String reason) {
        if (channel.isActive()) {
            channel.writeAndFlush(new CloseWebSocketFrame(closeCode, reason))
                    .addListener(future -> channel.close());
        } else {
            channel.close();
        }
    }

    /**
     * 通道是否活跃。
     *
     * @return true 活跃
     */
    public boolean isActive() {
        return channel.isActive();
    }
}

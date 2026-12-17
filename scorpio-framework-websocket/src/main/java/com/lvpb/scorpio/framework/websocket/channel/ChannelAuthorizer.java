package com.lvpb.scorpio.framework.websocket.channel;

import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import org.jspecify.annotations.Nullable;

/**
 * 频道授权器 SPI（ROOM 频道的业务授权挂点）。
 *
 * <p><b>语义</b>：USER/TENANT/PLATFORM 三频道按 Principal 规则内建判定；
 * <b>ROOM 频道是业务语义最重的</b>（订单房间/聊天室/协作文档）——是否
 * 可订阅归本 SPI 业务实现。DEVICE 频道（IoT 预留）同走本 SPI。
 * <b>未注册频道默认拒绝</b>（fail-closed——ChannelKey.parse 无法识别的
 * 前缀直接拒）。</p>
 *
 * <p>缺省实现：无 Bean 时 ROOM/DEVICE 一律拒绝（保守缺省——业务要用
 * 房间必须显式提供授权器）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface ChannelAuthorizer {

    /**
     * 频道是否可被主体订阅。
     *
     * @param principal 会话主体
     * @param channel   频道 key（已解析形态）
     * @return true 可订阅
     */
    boolean authorize(RealtimePrincipal principal,
                      ChannelKey channel);

    /**
     * 保守缺省（ROOM/DEVICE 一律拒绝）。
     */
    ChannelAuthorizer DENY_ALL = (principal, channel) -> false;
}

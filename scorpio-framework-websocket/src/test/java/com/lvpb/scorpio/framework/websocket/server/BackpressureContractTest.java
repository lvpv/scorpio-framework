package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.websocket.WsFixture;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 不可写时暂停读；超过空闲周期后以 4429 关闭并计入 slowClosed。
 */
class BackpressureContractTest {

    @Test
    void unwritableChannelStopsReadAndSlowCloses() {
        WebsocketMetrics metrics = new WebsocketMetrics();
        BackpressureHandler handler = new BackpressureHandler(Duration.ofMillis(200), metrics);
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        try {
            channel.config().setWriteBufferWaterMark(new WriteBufferWaterMark(1, 8));
            assertThat(channel.config().isAutoRead()).isTrue();
            channel.write(new TextWebSocketFrame("0123456789abcdef0123456789abcdef"));
            assertThat(channel.isWritable()).isFalse();
            assertThat(channel.config().isAutoRead()).isFalse();
            WsFixture.advance(channel, 250);
            assertThat(metrics.slowClosedCount()).isEqualTo(1);
            assertThat(WsFixture.closeCodes(WsFixture.drain(channel)))
                    .contains(WebsocketConstants.CLOSE_SLOW_CLIENT);
            assertThat(channel.isActive()).isFalse();
        } finally {
            WsFixture.finish(channel);
        }
    }
}

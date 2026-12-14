package com.lvpb.scorpio.framework.websocket.session;

import com.lvpb.scorpio.framework.websocket.WsFixture;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 注册表契约：断连清索引；用户键锁在并发认证下守住每用户上限。
 */
class RealtimeSessionRegistryContractTest {

    @Test
    void disconnectClearsAllIndexes() {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        EmbeddedChannel channel = new EmbeddedChannel();
        RealtimeSession session = new RealtimeSession("s1", channel);
        try {
            assertThat(registry.tryAdmitUnauthenticated(session, 10)).isTrue();
            registry.bindAuthenticated(session, WsFixture.user(1, 2), 5);
            registry.subscribe(session, "ROOM:1:a");
            assertThat(registry.findBySessionId("s1")).isSameAs(session);
            assertThat(registry.findByChannel("ROOM:1:a")).contains(session);
            assertThat(registry.findByUser(1L, 2L)).contains(session);
            assertThat(registry.unauthenticatedSize()).isZero();

            registry.unregister(session);
            assertThat(registry.findBySessionId("s1")).isNull();
            assertThat(registry.findByChannel("ROOM:1:a")).isEmpty();
            assertThat(registry.findByUser(1L, 2L)).isEmpty();
            assertThat(registry.size()).isZero();
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void singleThreadBindKeepsUserLimit() {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        RealtimePrincipal principal = WsFixture.user(1, 7);
        List<EmbeddedChannel> channels = new ArrayList<>();
        try {
            for (int i = 0; i < 10; i++) {
                EmbeddedChannel channel = new EmbeddedChannel();
                channels.add(channel);
                RealtimeSession session = new RealtimeSession("s" + i, channel);
                registry.tryAdmitUnauthenticated(session, 100);
                registry.bindAuthenticated(session, principal, 3);
            }
            assertThat(registry.findByUser(1L, 7L)).hasSize(3);
        } finally {
            channels.forEach(WsFixture::finish);
        }
    }

    @Test
    void concurrentBindDoesNotExceedUserLimit() throws Exception {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        RealtimePrincipal principal = WsFixture.user(1, 9);
        int threads = 32;
        int limit = 3;
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
        List<EmbeddedChannel> channels = Collections.synchronizedList(new ArrayList<>());
        try {
            for (int i = 0; i < threads; i++) {
                int index = i;
                pool.submit(() -> {
                    try {
                        assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                        EmbeddedChannel channel = new EmbeddedChannel();
                        channels.add(channel);
                        RealtimeSession session = new RealtimeSession(
                                "s" + index + "-" + UUID.randomUUID(), channel);
                        registry.tryAdmitUnauthenticated(session, 1_000);
                        registry.bindAuthenticated(session, principal, limit);
                    } catch (Throwable ex) {
                        errors.add(ex);
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(errors).isEmpty();
            assertThat(registry.findByUser(1L, 9L)).hasSize(limit);
        } finally {
            pool.shutdownNow();
            channels.forEach(WsFixture::finish);
        }
    }
}

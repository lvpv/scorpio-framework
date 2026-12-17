package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.sso.config.SaSsoClientModel;
import cn.dev33.satoken.sso.processor.SaSsoServerProcessor;
import cn.dev33.satoken.sso.template.SaSsoServerTemplate;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;

/**
 * 平台中心注销 → 向已登记且 {@code isPush/isSlo} 的 SSO Client 推送 {@code logoutCall}。
 *
 * <p>推送放到后台线程，避免阻塞 {@code /identity/auth/logout}（管理台「退出」体感卡顿）。
 * 同 userId 短时去重，避免 OAuth 吊销多 token 时重复出站。轻量可观测：耗时 + 登记 Client 数。</p>
 *
 * @author lvpb
 * @since 2026-12-11
 */
@Slf4j
public class SaSsoServerCenterLogoutListener {

    private static final Set<Long> INFLIGHT = ConcurrentHashMap.newKeySet();

    /** 累计推送次数（进程内；无外部指标系统时供日志对照） */
    private static final AtomicLong PUSH_TOTAL = new AtomicLong();

    /** 累计失败次数 */
    private static final AtomicLong PUSH_FAIL = new AtomicLong();

    private static final ExecutorService PUSH_EXECUTOR = Executors.newFixedThreadPool(2, new ThreadFactory() {
        private final AtomicInteger seq = new AtomicInteger();

        /**
         * 按接口约定实现。
         *
         * {@inheritDoc}
         *
         * @param r 结果
         * @return 结果
         */
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "scorpio-sso-logout-push-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        }
    });

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param event 事件
     */
    @EventListener
    public void onCenterLogout(AuthUserLogoutEvent event) {
        Long userId = Objects.isNull(event) ? null : event.getSessionUserId();
        if (Objects.isNull((userId))) {
            return;
        }
        if (!INFLIGHT.add(userId)) {
            return;
        }
        PUSH_EXECUTOR.execute(() -> {
            long started = System.currentTimeMillis();
            try {
                SaSsoServerTemplate tpl = SaSsoServerProcessor.instance.ssoServerTemplate;
                int clientCount = registeredClientCount(tpl);
                SaLogoutParameter param = tpl.getStpLogicOrGlobal().createSaLogoutParameter();
                tpl.pushToAllClientByLogoutCall(userId, param, null);
                long elapsed = System.currentTimeMillis() - started;
                long total = PUSH_TOTAL.incrementAndGet();
                log.info("{} 中心注销已推送 logoutCall: userId={}, clients={}, elapsedMs={}, pushTotal={}",
                        SsoConstants.LOG_PREFIX, userId, clientCount, elapsed, total);
            } catch (RuntimeException ex) {
                long elapsed = System.currentTimeMillis() - started;
                long fails = PUSH_FAIL.incrementAndGet();
                log.warn("{} 中心注销推送 logoutCall 失败: userId={}, elapsedMs={}, pushFail={}, err={}",
                        SsoConstants.LOG_PREFIX, userId, elapsed, fails, ex.getMessage());
            } finally {
                INFLIGHT.remove(userId);
            }
        });
    }

    private static int registeredClientCount(SaSsoServerTemplate tpl) {
        Map<String, SaSsoClientModel> clients = tpl.getServerConfig().getClients();
        return (Objects.isNull((clients)) || (clients).isEmpty()) ? 0 : clients.size();
    }
}

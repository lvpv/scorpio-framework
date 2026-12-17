package com.lvpb.scorpio.framework.datasource.manager;

import com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;

/**
 * 数据源生命周期管理 ——停机时优雅关闭所有动态数据源连接池
 *
 * <p>phase 使用模块内自定义常量（MAX_VALUE - 650），晚于其他资源关闭，
 * 确保所有 DB 操作完成后再关闭连接池。后续有统一管理需求时提升到 core。
 *
 * @author lvpb
 * @since 2026-09-08
 */
@Slf4j
public class DataSourceLifecycle implements SmartLifecycle {

    /** 停机阶段常量：在资源关闭之后、最后阶段之前 */
    public static final int SHUTDOWN_PHASE = Integer.MAX_VALUE - 650;

    private volatile boolean running = false;

    private final DynamicDataSourceManager dataSourceManager;

    /**
     * 构造方法
     *
     * @param dataSourceManager 数据源管理器
     */
    public DataSourceLifecycle(DynamicDataSourceManager dataSourceManager) {
        this.dataSourceManager = dataSourceManager;
    }

    /**
     * 启动组件。
     *
     * {@inheritDoc}
     */
    @Override
    public void start() {
        running = true;
    }

    /**
     * 停止组件。
     *
     * {@inheritDoc}
     */
    @Override
    public void stop() {
        running = false;
        // 优雅关闭所有动态数据源（含 Master + 租户 + 外部数据源）
        // Druid 连接池 close() 会等待活跃连接完成（maxWait 超时控制）
        dataSourceManager.closeAll();
        log.info("[scorpio][datasource] 数据源连接池已全部关闭");
    }

    /**
     * 是否正在运行。
     *
     * {@inheritDoc}
     *
     * @return 是否成立
     */
    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * 返回生命周期阶段。数值越大越晚关闭。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getPhase() {
        return SHUTDOWN_PHASE;
    }
}

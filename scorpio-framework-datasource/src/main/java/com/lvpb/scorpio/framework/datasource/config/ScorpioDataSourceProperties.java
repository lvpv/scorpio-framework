package com.lvpb.scorpio.framework.datasource.config;

import com.lvpb.scorpio.framework.datasource.constant.DataSourceConstants;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * datasource 模块配置面（15 号规格 Q-D03 终稿——四项 + 两组兼容保留）
 *
 * <p><b>零透传纪律</b>：dynamic-ds 原生配置 {@code spring.datasource.dynamic.*}
 * 直用不转发；本配置面只承载 scorpio 增强层自有项。</p>
 *
 * <p><b>白名单是"预置类型种子"而非完整清单</b>（用户裁决动态化修正）：完整
 * 三元组登记走 {@code DriverWhitelistRegistry} 运行时注册表——静态种子在装配期
 * 经 DatabaseRegistry 补全三元组后灌入；动态接入新驱动由管理端 register API
 * 登记，持久化归平台业务（框架注册表内存态）。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties("scorpio.datasource")
public class ScorpioDataSourceProperties {

    /** 增强层开关（X 裁决标准形态：默认开、引入即生效；false=回退 dynamic-ds 原生） */
    private boolean enabled = true;

    /** 驱动白名单预置类型种子（类型名列表，如 [mysql, dm]——三元组由方言表补全） */
    private List<String> driverWhitelist = new ArrayList<>();

    /** 多库迁移编排（Q-D06：默认关——重操作显式开启；migrate-ds 清单制） */
    private FlywaySettings flyway = new FlywaySettings();

    /** 默认连接池参数（平台管理界面新建数据源时的预填值——旧平台形态兼容保留） */
    private Defaults defaults = new Defaults();

    /** 数据源感知线程池配置（跨线程传递路由标识） */
    private Executor executor = new Executor();

    /**
     * 多库迁移编排设置。
     */
    @Data
    public static class FlywaySettings {

        /** 编排开关（默认 false——多库迁移是启动重操作，显式开启） */
        private boolean enabled = false;

        /** 要编排迁移的源清单（主源天然排除——SB 原生已跑；从库/只读库不入清单） */
        private List<String> migrateDs = new ArrayList<>();

        /** 迁移脚本位置（默认与主源共用——所有库同构语义） */
        private String locations = "classpath:db/migration";
    }

    /**
     * 默认连接池参数（管理界面预填值，逐项可改）。
     */
    @Data
    public static class Defaults {

        /** 默认初始连接数 */
        private int initialSize = DataSourceConstants.DEFAULT_INITIAL_SIZE;

        /** 默认最小空闲连接 */
        private int minIdle = DataSourceConstants.DEFAULT_MIN_IDLE;

        /** 默认最大活跃连接 */
        private int maxActive = DataSourceConstants.DEFAULT_MAX_ACTIVE;

        /** 默认获取连接超时（毫秒） */
        private long maxWait = DataSourceConstants.DEFAULT_MAX_WAIT;

        /** 空闲时检测连接有效性 */
        private boolean testWhileIdle = true;

        /** 连接有效性检测 SQL（兼容 Oracle） */
        private String validationQuery = "SELECT 1 FROM DUAL";
    }

    /**
     * 数据源感知线程池配置。
     */
    @Data
    public static class Executor {

        /** 核心线程数 */
        private int corePoolSize = 2;

        /** 最大线程数 */
        private int maxPoolSize = 8;

        /** 队列容量 */
        private int queueCapacity = 200;

        /** 线程名前缀 */
        private String threadNamePrefix = "ds-aware-";
    }
}

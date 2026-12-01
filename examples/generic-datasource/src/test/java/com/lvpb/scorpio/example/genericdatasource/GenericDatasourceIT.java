package com.lvpb.scorpio.example.genericdatasource;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder;
import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.datasource.database.DatabaseRegistry;
import com.lvpb.scorpio.framework.datasource.manager.DataSourceScope;
import com.lvpb.scorpio.framework.datasource.manager.DynamicDataSourceManager;
import java.sql.Connection;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用多源：动态注册 + Scope 切库可用，单库项目不必引入本坐标。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericDatasourceIT {

    /** 动态数据源管理器 */
    @Autowired
    private DynamicDataSourceManager dataSourceManager;

    /** 路由数据源 */
    @Autowired
    private DataSource dataSource;

    /** yml 预置 master/slave 已在路由表 */
    @Test
    void listsYamlRegisteredKeys() {
        assertThat(dataSourceManager.listDataSourceKeys()).contains("master", "slave");
    }

    /** 方言注册表在装配后可按 DbType 取到 MYSQL */
    @Test
    void databaseRegistryHasMysql() {
        assertThat(DatabaseRegistry.get(DbType.MYSQL)).isNotNull();
    }

    /** 运行时动态注册第三源，切库后能拿到连接 */
    @Test
    void registersRuntimeSourceAndSwitchesWithScope() throws Exception {
        dataSourceManager.addDataSource(
                "runtime",
                "jdbc:h2:mem:generic_ds_runtime;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "sa",
                "",
                "org.h2.Driver");
        assertThat(dataSourceManager.hasDataSource("runtime")).isTrue();

        try (DataSourceScope scope = DataSourceScope.use("runtime");
                Connection connection = dataSource.getConnection()) {
            assertThat(DynamicDataSourceContextHolder.peek()).isEqualTo("runtime");
            assertThat(connection).isNotNull();
            assertThat(connection.isValid(2)).isTrue();
        }
        assertThat(DynamicDataSourceContextHolder.peek()).isNull();
    }
}

package plugin.sample.ds;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 故意依赖 DataSource。父工厂白名单必须让这次装载失败。
 */
@Component
public class NeedsDataSource {

    /**
     * @param dataSource 宿主数据源，插件上下文里不应存在
     */
    @Autowired
    public NeedsDataSource(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * 仅用于持有注入结果。
     */
    public final DataSource dataSource;
}

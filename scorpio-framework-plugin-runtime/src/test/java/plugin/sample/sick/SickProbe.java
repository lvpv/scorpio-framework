package plugin.sample.sick;

import com.lvpb.scorpio.framework.plugin.runtime.PluginHealthIndicator;
import org.springframework.stereotype.Component;

/**
 * 健康检查失败夹具。装载后不得替换已有实例。
 */
@Component
public class SickProbe implements PluginHealthIndicator {

    @Override
    public boolean healthy() {
        return false;
    }
}

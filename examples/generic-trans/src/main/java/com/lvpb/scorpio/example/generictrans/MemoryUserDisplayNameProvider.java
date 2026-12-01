package com.lvpb.scorpio.example.generictrans;

import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import com.lvpb.scorpio.framework.trans.spi.DisplayNameProvider;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 内存展示名 Provider（通用场景桩）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemoryUserDisplayNameProvider implements DisplayNameProvider {

    @Override
    public String type() {
        return TransConstants.TYPE_USER;
    }

    @Override
    public Map<String, String> batchNames(Collection<String> ids) {
        Map<String, String> map = new HashMap<>();
        for (String id : ids) {
            if ("u-1".equals(id)) {
                map.put(id, "Alice");
            } else if ("u-2".equals(id)) {
                map.put(id, "Bob");
            }
        }
        return map;
    }
}

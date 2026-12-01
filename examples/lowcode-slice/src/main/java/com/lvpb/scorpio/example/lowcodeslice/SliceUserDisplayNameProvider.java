package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import com.lvpb.scorpio.framework.trans.spi.DisplayNameProvider;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 切片展示名 Provider。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class SliceUserDisplayNameProvider implements DisplayNameProvider {

    @Override
    public String type() {
        return TransConstants.TYPE_USER;
    }

    @Override
    public Map<String, String> batchNames(Collection<String> ids) {
        Map<String, String> map = new HashMap<>();
        for (String id : ids) {
            if ("u-slice".equals(id)) {
                map.put(id, "SliceUser");
            }
        }
        return map;
    }
}

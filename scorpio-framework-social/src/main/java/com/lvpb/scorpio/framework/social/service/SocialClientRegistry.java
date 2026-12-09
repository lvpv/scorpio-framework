package com.lvpb.scorpio.framework.social.service;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.exception.SocialReason;
import com.lvpb.scorpio.framework.social.spi.SocialClient;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NonNull;

/**
 * 社交连接器注册表（按 {@link SocialPlatform} 唯一）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class SocialClientRegistry {

    private final Map<SocialPlatform, SocialClient> clients = new EnumMap<>(SocialPlatform.class);

    /**
     * 注册一批连接器。
     *
     * @param socialClients Spring 收集的连接器
     */
    public SocialClientRegistry(@NonNull List<SocialClient> socialClients) {
        for (SocialClient client : socialClients) {
            SocialPlatform platform = client.platform();
            if (ObjectUtil.isNull(platform)) {
                continue;
            }
            if (clients.containsKey(platform)) {
                throw new FrameworkException(SocialReason.SOCIAL_CLIENT_DUPLICATE);
            }
            clients.put(platform, client);
        }
    }

    /**
     * 按平台取连接器。
     *
     * @param platform 平台
     * @return 连接器
     */
    public @NonNull SocialClient require(@NonNull SocialPlatform platform) {
        SocialClient client = clients.get(platform);
        if (ObjectUtil.isNull(client)) {
            throw new FrameworkException(SocialReason.SOCIAL_CLIENT_NOT_FOUND);
        }
        return client;
    }

    /**
     * 已注册平台。
     *
     * @return 平台集合
     */
    public @NonNull Collection<SocialPlatform> platforms() {
        return List.copyOf(clients.keySet());
    }
}

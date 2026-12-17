package com.lvpb.scorpio.framework.sso.core;

import cn.dev33.satoken.sso.SaSsoManager;
import cn.dev33.satoken.sso.config.SaSsoClientModel;
import cn.dev33.satoken.sso.config.SaSsoServerConfig;
import com.lvpb.scorpio.framework.sso.spi.SsoClientConfig;
import com.lvpb.scorpio.framework.sso.spi.SsoClientProvider;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;

/**
 * 把 {@link com.lvpb.scorpio.framework.sso.spi.SsoClientProvider} 的接入方注册进 Sa-Token SSO 服务端。
 *
 * <p>Sa-Token 的 clients 只接受 yml 和 {@code addClient}。
 * 本类启动时从 {@link SsoClientProvider} 全量加载，写入
 * {@code SaSsoManager.getServerConfig().clients}。同名项以后写入的为准。</p>
 *
 * <p>未实现 {@code SsoClientProvider} 时使用 {@code sa-token.sso-server.clients.*}。
 * 实现了 SPI 时，启动注册覆盖同名 yml 项，数据库中的接入方是运行时来源。
 * 两条路线都为空时，自动配置在单例就绪后拒绝启动。</p>
 *
 * <p><b>转译</b>：
 * {@code allowUrlList} 拼成官方逗号分隔的 allowUrl。
 * 调用方只接触本模块的配置对象，不直接组装 {@code SaSsoClientModel}。</p>
 *
 * <p><b>时序契约</b>：注册必须晚于官方 {@code SaSsoBeanInject} 的配置注入
 * （@Autowired 期）——本桥经 AutoConfiguration 的
 * {@code afterSingletonsInstantiated} 调用（全部单例就绪后），时序安全。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class SsoClientDataBridge {

    private final @Nullable SsoClientProvider clientProvider;

    /**
     * 构造注入（v1.2：可空——SPI 未实现时走官方 yml 路线）。
     *
     * @param clientProvider 接入方注册表 SPI（可空）
     */
    public SsoClientDataBridge(@Nullable SsoClientProvider clientProvider) {
        this.clientProvider = clientProvider;
    }

    /**
     * 是否为 SPI 路线（yml 兼容判定用）。
     *
     * @return true 表示 SPI 已实现
     */
    public boolean hasProvider() {
        return Objects.nonNull((clientProvider));
    }

    /**
     * 全量注册（启动期调用一次）。
     *
     * @return 注册数量
     */
    public int registerAll() {
        if (Objects.isNull((clientProvider))) {
            log.info("[scorpio] SsoClientProvider 未实现——走官方 yml 注册路线（sa-token.sso-server.clients.*）");
            return 0;
        }
        List<SsoClientConfig> configs = clientProvider.loadClients();
        if ((Objects.isNull((configs)) || (configs).isEmpty())) {
            log.warn("[scorpio] SSO 接入方注册表为空——认证中心无任何接入方（redirect 校验将全部拒绝）");
            return 0;
        }
        SaSsoServerConfig serverConfig = SaSsoManager.getServerConfig();
        int registered = 0;
        for (SsoClientConfig config : configs) {
            if (Objects.isNull((config)) || (!StringUtils.hasText((config.client())))) {
                log.warn("[scorpio] SSO 接入方配置缺少 client 标识——跳过: {}", config);
                continue;
            }
            serverConfig.addClient(translate(config));
            registered++;
            log.info("[scorpio] SSO 接入方已注册: client={}, allowUrl={}",
                    config.client(), config.allowUrlList());
        }
        return registered;
    }

    /**
     * 热更新重放（运行期调用——管理端增删改接入方后即时生效）。
     *
     * <p>重放以数据库为准：先清空已注册接入方，再按 SPI 全量写入。
     * 注册表后全量重载（Map put 覆盖语义的完整形态：删除行须从 Map
     * 摘除，put 只能覆盖不能删除，故清空重放）。S-Degrade：Provider
     * 缺席时 no-op（回退 yml 路线的注册表不归本桥管）。</p>
     *
     * @return 重放后注册数量
     */
    public int refresh() {
        if (Objects.isNull((clientProvider))) {
            log.info("[scorpio] SsoClientProvider 未实现——热更新跳过（yml 注册路线不归本桥管）");
            return 0;
        }
        SaSsoServerConfig serverConfig = SaSsoManager.getServerConfig();
        serverConfig.getClients().clear();
        return registerAll();
    }

    /**
     * SsoClientConfig → SaSsoClientModel 全量转译（组件模型不外泄的桥内操作）。
     *
     * @param config scorpio record
     * @return Sa-Token 注册模型
     */
    @NonNull
    private SaSsoClientModel translate(@NonNull SsoClientConfig config) {
        SaSsoClientModel model = new SaSsoClientModel();
        model.setClient(config.client());
        // List → 官方逗号分隔 String（checkRedirectUrl 按逗号拆解白名单）
        model.setAllowUrl(String.join(",", Objects.isNull((config.allowUrlList())) ? java.util.List.of() : (config.allowUrlList())));
        model.setSecretKey(Objects.isNull(config.secretKey()) ? "" : config.secretKey());
        if (Objects.nonNull((config.isPush()))) {
            model.setIsPush(config.isPush());
        }
        if (Objects.nonNull((config.isSlo()))) {
            model.setIsSlo(config.isSlo());
        }
        if ((StringUtils.hasText((config.serverUrl())))) {
            model.setServerUrl(config.serverUrl());
        }
        if ((StringUtils.hasText((config.pushUrl())))) {
            model.setPushUrl(config.pushUrl());
        }
        return model;
    }
}

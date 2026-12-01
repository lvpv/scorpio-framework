package com.lvpb.scorpio.framework.sso.core;

import cn.dev33.satoken.sso.SaSsoManager;
import cn.dev33.satoken.sso.config.SaSsoClientModel;
import cn.dev33.satoken.sso.config.SaSsoServerConfig;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.sso.spi.SsoClientConfig;
import com.lvpb.scorpio.framework.sso.spi.SsoClientProvider;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * SSO Client 注册表桥（21 号规格二.1——官方无 Data Loader 的 scorpio 必做差异项）
 *
 * <p><b>官方缺口</b>：{@code SaSsoServerConfig.clients} 注册表只有 yml
 * （sa-token.sso-server.clients.*）与代码 {@code addClient} 两种注册姿势——
 * 无 SPI。本桥启动期从 {@link SsoClientProvider} 全量加载，转译注册进
 * {@code SaSsoManager.getServerConfig().clients}（Map put 覆盖语义——热更新
 * 重放即覆盖，backlog 扩展点）。</p>
 *
 * <p><b>双路线兼容</b>（v1.2——SPI 可选化）：SsoClientProvider 未实现时
 * 回退官方 yml 注册路线（{@code sa-token.sso-server.clients.*}——官方
 * SaSsoBeanRegister 绑定进同一 clients Map）；SPI 实现时启动期注册覆盖
 * yml 同名项（Map put 覆盖语义——DB 为运行时权威源）。双路线均空才触发
 * 红线（AutoConfiguration afterSingletons 判定——此时官方注入已完成，时序安全）。</p>
 *
 * <p><b>转译规则</b>（1.46 字节码实证字段面）：
 * allowUrlList join 为官方逗号分隔 allowUrl String
 * （{@code checkRedirectUrl} 按 {@code split(",")} 解析）；SaSsoClientModel
 * 不外泄（三面分治：数据面归 SPI、协议面归组件）。</p>
 *
 * <p><b>时序契约</b>：注册必须晚于官方 {@code SaSsoBeanInject} 的配置注入
 * （@Autowired 期）——本桥经 AutoConfiguration 的
 * {@code afterSingletonsInstantiated} 调用（全部单例就绪后），时序安全。</p>
 *
 * @author lvpb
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
        return ObjectUtil.isNotNull(clientProvider);
    }

    /**
     * 全量注册（启动期调用一次）。
     *
     * @return 注册数量
     */
    public int registerAll() {
        if (ObjectUtil.isNull(clientProvider)) {
            log.info("[scorpio] SsoClientProvider 未实现——走官方 yml 注册路线（sa-token.sso-server.clients.*）");
            return 0;
        }
        List<SsoClientConfig> configs = clientProvider.loadClients();
        if (CollUtil.isEmpty(configs)) {
            log.warn("[scorpio] SSO 接入方注册表为空——认证中心无任何接入方（redirect 校验将全部拒绝）");
            return 0;
        }
        SaSsoServerConfig serverConfig = SaSsoManager.getServerConfig();
        int registered = 0;
        for (SsoClientConfig config : configs) {
            if (ObjectUtil.isNull(config) || StrUtil.isBlank(config.client())) {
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
     * <p><b>语义</b>：DB 为运行时权威源（21 号 v1.2 裁决）——重放=清空
     * 注册表后全量重载（Map put 覆盖语义的完整形态：删除行须从 Map
     * 摘除，put 只能覆盖不能删除，故清空重放）。S-Degrade：Provider
     * 缺席时 no-op（回退 yml 路线的注册表不归本桥管）。</p>
     *
     * @return 重放后注册数量
     */
    public int refresh() {
        if (ObjectUtil.isNull(clientProvider)) {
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
        model.setAllowUrl(CollUtil.join(config.allowUrlList(), ","));
        model.setSecretKey(StrUtil.emptyIfNull(config.secretKey()));
        if (ObjectUtil.isNotNull(config.isPush())) {
            model.setIsPush(config.isPush());
        }
        if (ObjectUtil.isNotNull(config.isSlo())) {
            model.setIsSlo(config.isSlo());
        }
        if (StrUtil.isNotBlank(config.serverUrl())) {
            model.setServerUrl(config.serverUrl());
        }
        if (StrUtil.isNotBlank(config.pushUrl())) {
            model.setPushUrl(config.pushUrl());
        }
        return model;
    }
}

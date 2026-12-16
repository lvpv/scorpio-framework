package com.lvpb.scorpio.framework.trans;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.enums.EnableStatus;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.page.PageResult;
import com.lvpb.scorpio.framework.trans.annotation.Translate;
import com.lvpb.scorpio.framework.trans.annotation.TranslateField;
import com.lvpb.scorpio.framework.trans.annotation.TranslateResult;
import com.lvpb.scorpio.framework.trans.aop.TranslateResultAspect;
import com.lvpb.scorpio.framework.trans.cache.InProcessTransCache;
import com.lvpb.scorpio.framework.trans.cache.TransCache;
import com.lvpb.scorpio.framework.trans.cache.TransCacheKey;
import com.lvpb.scorpio.framework.trans.config.ReflectiveTransMasker;
import com.lvpb.scorpio.framework.trans.config.ScorpioTransAutoConfiguration;
import com.lvpb.scorpio.framework.trans.config.ScorpioTransProperties;
import com.lvpb.scorpio.framework.trans.config.ScorpioTransProperties.UnknownValuePolicy;
import com.lvpb.scorpio.framework.trans.core.TransFieldMetaResolver;
import com.lvpb.scorpio.framework.trans.core.TransFieldSpec;
import com.lvpb.scorpio.framework.trans.core.TranslationService;
import com.lvpb.scorpio.framework.trans.dict.DictChangedEvent;
import com.lvpb.scorpio.framework.trans.dict.TransDictProviderAdapter;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import com.lvpb.scorpio.framework.trans.mask.TransMasker;
import com.lvpb.scorpio.framework.trans.spi.CompositeDictLabelProvider;
import com.lvpb.scorpio.framework.trans.spi.DictLabelProvider;
import com.lvpb.scorpio.framework.trans.spi.DisplayNameProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.ClassUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * trans 契约：批查、未知值、深度、枚举、包装类型、行规格、缓存失效、租户与可选依赖。
 */
public class TransContractTest {

    @AfterEach
    void clearContexts() {
        TenantContext.clear();
        UserContext.clear();
    }

    @Test
    void defaultsAreZeroConfig() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getMaxBatchSize()).isEqualTo(1000);
        assertThat(properties.getUnknownValuePolicy()).isEqualTo(UnknownValuePolicy.KEEP_VALUE);
        assertThat(properties.isTenantIsolation()).isFalse();
        assertThat(properties.isStrictProviderErrors()).isFalse();
        assertThat(properties.getPlaceholderText()).isEqualTo("未知");
    }

    @Test
    void contextWithoutCacheHasAspectAndNoRedisson() throws Exception {
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
        runner().withBean(DictLabelProvider.class, () -> dict)
                .withUserConfiguration(AspectProbeConfig.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(TranslateResultAspect.class);
                    assertThat(context).hasSingleBean(TranslationService.class);
                    for (String name : context.getBeanDefinitionNames()) {
                        Class<?> type = context.getBeanFactory().getType(name);
                        if (type != null) {
                            assertThat(type.getName().toLowerCase(Locale.ROOT)).doesNotContain("redisson");
                        }
                    }
                    assertAbsent(context, "org.redisson.api.RedissonClient");
                    assertAbsent(context, "com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService");
                    GenderVo loaded = context.getBean(TranslatedEndpoint.class).load();
                    assertThat(loaded.genderName).isEqualTo("男");
                    assertThat(dict.seen).hasSize(1);
                });
    }

    @Test
    void maskWithoutCryptoFailsAndDoesNotWritePlaintext() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
        TranslationService service = service(properties, List.of(dict), List.of(), cache(properties), null);
        MaskedVo vo = new MaskedVo();
        vo.gender = "M";

        assertThatThrownBy(() -> service.translate(vo))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(TransReason.TRANS_MASK_REQUIRED);
        assertThat(vo.genderName).isNull();
    }

    @Test
    void maskCallsDesensitizer() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
        TransMasker masker = new ReflectiveTransMasker(new FakeMask());
        TranslationService service = service(properties, List.of(dict), List.of(), cache(properties), masker);
        MaskedVo vo = new MaskedVo();
        vo.gender = "M";

        service.translate(vo);

        assertThat(vo.genderName).isEqualTo("#mobile:男");
    }

    @Test
    void oneListBatchesOnceAndRowsShareTheCache() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男", "F", "女")));
        MapNames names = new MapNames("user", Map.of("9", "张三", "8", "李四"));
        TranslationService service = service(properties, List.of(dict), List.of(names), cache(properties), null);

        GenderVo first = person("M", "9");
        GenderVo second = person("F", "8");
        GenderVo third = person("M", "9");
        service.translate(List.of(first, second, third));

        assertThat(dict.seen).hasSize(1);
        assertThat(dict.seen.getFirst()).containsExactly("M", "F");
        assertThat(names.seen).hasSize(1);
        assertThat(names.seen.getFirst()).containsExactly("9", "8");
        assertThat(first.genderName).isEqualTo("男");
        assertThat(second.userName).isEqualTo("李四");

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("gender", "M");
        row.put("userId", "9");
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("gender", "F");
        row.put("nested", nested);
        service.translateRows(List.of(row), List.of(
                TransFieldSpec.dict("gender", "genderName", "gender"),
                TransFieldSpec.name("userId", "userName", "user")));

        assertThat(dict.seen).hasSize(1);
        assertThat(names.seen).hasSize(1);
        assertThat(row.get("genderName")).isEqualTo("男");
        assertThat(row.get("userName")).isEqualTo("张三");
        assertThat(nested.get("gender")).isEqualTo("F");
        assertThat(nested).doesNotContainKey("genderName");
    }

    @Test
    void batchSplitsAtMaxBatchSize() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        properties.setMaxBatchSize(2);
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男", "F", "女", "X", "未知性别")));
        TranslationService service = service(properties, List.of(dict), List.of(), cache(properties), null);
        service.translate(List.of(person("M", null), person("F", null), person("X", null)));

        assertThat(dict.seen).hasSize(2);
        assertThat(dict.seen.get(0)).containsExactly("M", "F");
        assertThat(dict.seen.get(1)).containsExactly("X");
    }

    @Test
    void unknownValuePolicies() {
        assertThat(translateUnknown(UnknownValuePolicy.KEEP_VALUE, null).genderName).isEqualTo("M");
        GenderVo nulled = translateUnknown(UnknownValuePolicy.NULL, null);
        assertThat(nulled.genderName).isNull();
        assertThat(translateUnknown(UnknownValuePolicy.EMPTY, null).genderName).isEqualTo("");
        assertThat(translateUnknown(UnknownValuePolicy.PLACEHOLDER, "暂无").genderName).isEqualTo("暂无");
    }

    @Test
    void providerErrorUsesUnknownValueUnlessStrict() {
        ScorpioTransProperties open = new ScorpioTransProperties();
        TranslationService lenient = service(open, List.of(new BrokenDict()), List.of(), cache(open), null);
        GenderVo kept = person("M", null);
        lenient.translate(kept);
        assertThat(kept.genderName).isEqualTo("M");

        ScorpioTransProperties strict = new ScorpioTransProperties();
        strict.setStrictProviderErrors(true);
        TranslationService failing = service(strict, List.of(new BrokenDict()), List.of(), cache(strict), null);
        assertThatThrownBy(() -> failing.translate(person("M", null)))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(TransReason.TRANS_PROVIDER_FAILED);
    }

    @Test
    void depthStopsOneBranchAndKeepsSiblings() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        properties.setMaxDepth(0);
        MapDict dict = new MapDict(Map.of(
                "yn", Map.of("M", "是", "F", "否"),
                "kind", Map.of("A", "甲")));
        TranslationService service = service(properties, List.of(dict), List.of(), cache(properties), null);
        Root root = new Root();
        root.flag = "M";
        root.kind = "A";
        root.child = new Node();
        root.child.flag = "F";

        service.translate(root);

        assertThat(root.flagName).isEqualTo("是");
        assertThat(root.kindName).isEqualTo("甲");
        assertThat(root.child.flagName).isNull();
        assertThat(dict.seen).hasSize(2);
        assertThat(dict.seen.get(0)).containsExactly("M");
        assertThat(dict.seen.get(1)).containsExactly("A");
    }

    @Test
    void enableStatusTranslatesToLabel() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        TranslationService service = service(properties, List.of(), List.of(), cache(properties), null);
        StatusVo vo = new StatusVo();
        vo.status = EnableStatus.ENABLED;

        service.translate(vo);

        assertThat(vo.statusName).isEqualTo("启用");
    }

    @Test
    void actionResultPageIsTranslated() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
        TranslationService service = service(properties, List.of(dict), List.of(), cache(properties), null);
        GenderVo vo = person("M", null);
        ActionResult<PageResult<GenderVo>> result = ActionResult.success(PageResult.of(1, 10, 1, List.of(vo)));

        service.translate(result);

        assertThat(vo.genderName).isEqualTo("男");
        assertThat(dict.seen).hasSize(1);
    }

    @Test
    void translateRowsCoversEnumAndInlineWithoutCachingInline() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        RecordingCache recording = new RecordingCache();
        TranslationService service = service(properties, List.of(), List.of(), recording, null);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("status", EnableStatus.ENABLED.name());
        row.put("city", "HZ");

        service.translateRows(List.of(row), List.of(
                TransFieldSpec.ofEnum("status", "statusName", EnableStatus.class),
                TransFieldSpec.inline("city", "cityName", Map.of("HZ", "杭州"))));

        assertThat(row.get("statusName")).isEqualTo("启用");
        assertThat(row.get("cityName")).isEqualTo("杭州");
        assertThat(recording.writes).isEmpty();
    }

    @Test
    void rollbackKeepsCacheAndDictEventDoesNotClearNames() {
        runner().withUserConfiguration(TxConfig.class).run(context -> {
            assertThat(context).hasNotFailed();
            TransCache cache = context.getBean(TransCache.class);
            TransCacheKey dictKey = TransCacheKey.ofDict(null, "gender", "M");
            TransCacheKey nameKey = TransCacheKey.ofName(null, "user", "9");
            cache.put(dictKey, "男");
            cache.put(nameKey, "张三");
            TransactionTemplate tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));

            tx.executeWithoutResult(status -> {
                assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isTrue();
                context.publishEvent(new DictChangedEvent("gender"));
                status.setRollbackOnly();
            });
            assertThat(cache.get(dictKey)).isEqualTo("男");
            assertThat(cache.get(nameKey)).isEqualTo("张三");

            tx.executeWithoutResult(status -> context.publishEvent(new DictChangedEvent("gender")));
            assertThat(cache.get(dictKey)).isNull();
            assertThat(cache.get(nameKey)).isEqualTo("张三");
        });
    }

    @Test
    void nullTenantStaysGlobalAndIsNotRewrittenToOne() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
        InProcessTransCache cache = cache(properties);
        TranslationService service = service(properties, List.of(dict), List.of(), cache, null);
        GenderVo vo = person("M", null);

        service.translate(vo);

        assertThat(vo.genderName).isEqualTo("男");
        assertThat(dict.tenants).hasSize(1);
        assertThat(dict.tenants.getFirst()).isNull();
        assertThat(cache.get(TransCacheKey.ofDict(null, "gender", "M"))).isEqualTo("男");
        assertThat(cache.get(TransCacheKey.ofDict(1L, "gender", "M"))).isNull();
        assertThat(TransCacheKey.tenantSegment(null)).isEqualTo("global");
        assertThat(TransCacheKey.businessKey(TransCacheKey.ofDict(null, "gender", "M"))).isEqualTo("global:gender:M");

        TenantContext.setTenantId(8L);
        MapDict tenantDict = new MapDict(Map.of("gender", Map.of("M", "男")));
        InProcessTransCache tenantCache = cache(properties);
        TranslationService tenantService = service(properties, List.of(tenantDict), List.of(), tenantCache, null);
        GenderVo tenantVo = person("M", null);
        tenantService.translate(tenantVo);
        assertThat(tenantDict.tenants.getFirst()).isEqualTo(8L);
        assertThat(tenantCache.get(TransCacheKey.ofDict(8L, "gender", "M"))).isEqualTo("男");
        assertThat(tenantCache.get(TransCacheKey.ofDict(1L, "gender", "M"))).isNull();
        assertThat(tenantCache.get(TransCacheKey.ofDict(null, "gender", "M"))).isNull();
    }

    @Test
    void tenantIsolationSkipsProviderAndCache() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        properties.setTenantIsolation(true);
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
        InProcessTransCache cache = cache(properties);
        cache.put(TransCacheKey.ofDict(null, "gender", "M"), "男");
        TranslationService service = service(properties, List.of(dict), List.of(), cache, null);
        GenderVo vo = person("M", null);

        service.translate(vo);

        assertThat(dict.seen).isEmpty();
        assertThat(vo.genderName).isEqualTo("M");
        assertThat(cache.get(TransCacheKey.ofDict(null, "gender", "M"))).isEqualTo("男");
    }

    @Test
    void twoDictProvidersDivideOneBatch() {
        PrimaryDict primary = new PrimaryDict();
        SecondaryDict secondary = new SecondaryDict();
        runner().withBean(PrimaryDict.class, () -> primary)
                .withBean(SecondaryDict.class, () -> secondary)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    TranslationService service = context.getBean(TranslationService.class);
                    GenderVo male = person("M", null);
                    GenderVo female = person("F", null);
                    service.translate(List.of(male, female));
                    assertThat(male.genderName).isEqualTo("男");
                    assertThat(female.genderName).isEqualTo("女");
                    assertThat(primary.seen).hasSize(1);
                    assertThat(primary.seen.getFirst()).containsExactly("M", "F");
                    assertThat(secondary.seen).hasSize(1);
                    assertThat(secondary.seen.getFirst()).containsExactly("F");
                });
    }

    @Test
    void labelsOfDefaultWarnsOnceAtStartup() {
        Logger logger = (Logger) LoggerFactory.getLogger(CompositeDictLabelProvider.class);
        Level previous = logger.getLevel();
        logger.setLevel(Level.WARN);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            OnlySingle single = new OnlySingle();
            assertThat(CompositeDictLabelProvider.overridesLabelsOf(single)).isFalse();
            assertThat(CompositeDictLabelProvider.overridesLabelsOf(
                    new MapDict(Map.of("gender", Map.of("M", "男"))))).isTrue();
            ScorpioTransProperties properties = new ScorpioTransProperties();
            TranslationService service = service(properties, List.of(single), List.of(), cache(properties), null);
            assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("未覆盖 labelsOf"));
            int afterStart = appender.list.size();
            GenderVo vo = person("M", null);
            service.translate(vo);
            assertThat(vo.genderName).isEqualTo("男");
            assertThat(appender.list).hasSize(afterStart);
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previous);
        }
    }

    @Test
    void duplicateDisplayNameTypeFailsStartup() {
        runner().withBean("userNamesA", DisplayNameProvider.class, () -> new MapNames("user", Map.of()))
                .withBean("userNamesB", DisplayNameProvider.class, () -> new MapNames("user", Map.of()))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(findFramework(context.getStartupFailure()).getReason())
                            .isEqualTo(TransReason.TRANS_PROVIDER_TYPE_CONFLICT);
                });
    }

    @Test
    void specSourcesAreMutuallyExclusive() {
        assertThatThrownBy(() -> new TransFieldSpec("a", "b", "dict", "name", null, null, "", ""))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(TransReason.TRANS_FIELD_CONFIG_CONFLICT);
        assertThatThrownBy(() -> new TransFieldSpec("a", "b", null, null, null, null, "", ""))
                .isInstanceOf(FrameworkException.class);
        assertThatThrownBy(() -> new TransFieldSpec("a", "b", null, null, EnableStatus.class, Map.of("1", "一"), "", ""))
                .isInstanceOf(FrameworkException.class);
    }

    @Test
    void targetDerivationPrefersExplicitName() {
        assertThat(TransFieldMetaResolver.deriveTarget("deptId")).isEqualTo("deptName");
        assertThat(TransFieldMetaResolver.deriveTarget("orgCode")).isEqualTo("orgName");
        assertThat(TransFieldMetaResolver.deriveTarget("status")).isEqualTo("statusName");
        assertThat(TransFieldMetaResolver.deriveTarget("userType")).isEqualTo("userTypeName");

        ScorpioTransProperties properties = new ScorpioTransProperties();
        MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
        TranslationService service = service(properties, List.of(dict), List.of(), cache(properties), null);
        ExplicitVo vo = new ExplicitVo();
        vo.gender = "M";
        service.translate(vo);
        assertThat(vo.labelText).isEqualTo("男");
        assertThat(vo.genderName).isNull();
    }

    @Test
    void excelToLabelReusesDictMapAndDoesNotClearNames() {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        FullDict dict = new FullDict();
        InProcessTransCache cache = cache(properties);
        TranslationService service = service(properties, List.of(dict), List.of(), cache, null);
        TransDictProviderAdapter adapter = new TransDictProviderAdapter(service);

        assertThat(adapter.toLabel("gender", "M")).isEqualTo("男");
        assertThat(adapter.toLabel("gender", "F")).isEqualTo("女");
        assertThat(adapter.toLabel("gender", "X")).isEqualTo("X");
        assertThat(dict.allCalls).isEqualTo(1);
        assertThat(dict.batchCalls).isZero();
        assertThat(cache.get(TransCacheKey.ofDict(null, "gender", "M"))).isEqualTo("男");

        GenderVo vo = person("M", null);
        service.translate(vo);
        assertThat(vo.genderName).isEqualTo("男");
        assertThat(dict.batchCalls).isZero();

        assertThat(adapter.labelValueMap("gender")).containsEntry("男", "M");
        assertThat(adapter.dropdownLabels("gender")).contains("男", "女");

        cache.put(TransCacheKey.ofName(null, "user", "9"), "张三");
        service.clearDictCache();
        assertThat(cache.get(TransCacheKey.ofDict(null, "gender", "M"))).isNull();
        assertThat(cache.get(TransCacheKey.ofName(null, "user", "9"))).isEqualTo("张三");
        assertThat(adapter.toLabel("gender", "M")).isEqualTo("男");
        assertThat(dict.allCalls).isEqualTo(4);
    }

    @Test
    void recordIsSkippedWithoutFieldWrite() {
        withLog(TranslationService.class, appender -> {
            ScorpioTransProperties properties = new ScorpioTransProperties();
            MapDict dict = new MapDict(Map.of("gender", Map.of("M", "男")));
            TranslationService service = service(properties, List.of(dict), List.of(), cache(properties), null);
            Coded coded = new Coded("M", null);
            service.translate(coded);
            assertThat(coded.genderName()).isNull();
            assertThat(dict.seen).isEmpty();
            assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("record"));
        });
    }

    @Test
    void unknownWrapperWarns() {
        withLog(TranslationService.class, appender -> {
            ScorpioTransProperties properties = new ScorpioTransProperties();
            TranslationService service = service(properties, List.of(), List.of(), cache(properties), null);
            service.translate(new Wrapper());
            assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("不认识的返回类型"));
        });
    }

    @Test
    void mainTypesDoNotLinkCacheClientOrDesensitizeService() throws Exception {
        assertThat(classBytes(TranslationService.class)).doesNotContain("CacheClient").doesNotContain("DesensitizeService");
        assertThat(classBytes(ScorpioTransAutoConfiguration.class))
                .doesNotContain("CacheClient")
                .doesNotContain("DesensitizeService")
                .doesNotContain("Redisson")
                .doesNotContain("redisson");
        Class<?> cacheBridge = Class.forName(
                "com.lvpb.scorpio.framework.trans.config.ScorpioTransAutoConfiguration$CacheBridgeConfiguration");
        Class<?> cryptoBridge = Class.forName(
                "com.lvpb.scorpio.framework.trans.config.ScorpioTransAutoConfiguration$CryptoBridgeConfiguration");
        assertThat(classBytes(cacheBridge)).contains("CacheClient");
        assertThat(classBytes(cryptoBridge)).contains("DesensitizeService");
    }

    private static GenderVo translateUnknown(UnknownValuePolicy policy, String placeholder) {
        ScorpioTransProperties properties = new ScorpioTransProperties();
        properties.setUnknownValuePolicy(policy);
        if (placeholder != null) {
            properties.setPlaceholderText(placeholder);
        }
        TranslationService service = service(properties, List.of(new MapDict(Map.of())), List.of(), cache(properties), null);
        GenderVo vo = person("M", null);
        service.translate(vo);
        return vo;
    }

    private static TranslationService service(ScorpioTransProperties properties,
                                              List<DictLabelProvider> dicts,
                                              List<DisplayNameProvider> names,
                                              TransCache cache,
                                              TransMasker masker) {
        return new TranslationService(properties, dicts, names, cache, masker);
    }

    private static InProcessTransCache cache(ScorpioTransProperties properties) {
        return new InProcessTransCache(properties);
    }

    private static GenderVo person(String gender, String userId) {
        GenderVo vo = new GenderVo();
        vo.gender = gender;
        vo.userId = userId;
        return vo;
    }

    private static ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ScorpioTransAutoConfiguration.class));
    }

    private static void assertAbsent(org.springframework.context.ApplicationContext context, String typeName) {
        if (!ClassUtils.isPresent(typeName, TransContractTest.class.getClassLoader())) {
            return;
        }
        try {
            Class<?> type = Class.forName(typeName);
            assertThat(context.getBeanNamesForType(type, false, false)).isEmpty();
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static FrameworkException findFramework(Throwable error) {
        Throwable cursor = error;
        while (cursor != null) {
            if (cursor instanceof FrameworkException framework) {
                return framework;
            }
            cursor = cursor.getCause();
        }
        throw new AssertionError(error);
    }

    private static void withLog(Class<?> type, java.util.function.Consumer<ListAppender<ILoggingEvent>> body) {
        Logger logger = (Logger) LoggerFactory.getLogger(type);
        Level previous = logger.getLevel();
        logger.setLevel(Level.WARN);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            body.accept(appender);
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previous);
        }
    }

    private static String classBytes(Class<?> type) throws IOException {
        String path = type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class AspectProbeConfig {
        @Bean
        TranslatedEndpoint translatedEndpoint() {
            return new TranslatedEndpoint();
        }
    }

    public static class FakeMask {
        public String desensitize(String maskType, String raw) {
            return "#" + maskType + ":" + raw;
        }
    }

    static class TranslatedEndpoint {
        @TranslateResult
        public GenderVo load() {
            return person("M", null);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TxConfig {
        @Bean
        PlatformTransactionManager transactionManager() {
            return new ManualTransactionManager();
        }
    }

    static final class ManualTransactionManager extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }

    @Translate
    static class GenderVo {
        @TranslateField(dictType = "gender")
        public String gender;
        public String genderName;
        @TranslateField(type = "user")
        public String userId;
        public String userName;
    }

    @Translate
    static class MaskedVo {
        @TranslateField(dictType = "gender", maskType = "mobile")
        public String gender;
        public String genderName;
    }

    @Translate
    static class ExplicitVo {
        @TranslateField(dictType = "gender", target = "labelText")
        public String gender;
        public String genderName;
        public String labelText;
    }

    @Translate
    static class StatusVo {
        @TranslateField
        public EnableStatus status;
        public String statusName;
    }

    @Translate
    static class Root {
        @TranslateField(dictType = "yn")
        public String flag;
        public String flagName;
        @TranslateField(dictType = "kind")
        public String kind;
        public String kindName;
        public Node child;
    }

    @Translate
    static class Node {
        @TranslateField(dictType = "yn")
        public String flag;
        public String flagName;
    }

    @Translate
    record Coded(@TranslateField(dictType = "gender") String gender, String genderName) {
    }

    static class Wrapper {
        public String value = "x";
    }

    static final class MapDict implements DictLabelProvider {
        private final Map<String, Map<String, String>> tables;
        private final List<List<String>> seen = new ArrayList<>();
        private final List<Long> tenants = new ArrayList<>();

        MapDict(Map<String, Map<String, String>> tables) {
            this.tables = tables;
        }

        @Override
        public String labelOf(String dictType, String value, Long tenantId) {
            Map<String, String> table = tables.getOrDefault(dictType, Map.of());
            return table.get(value);
        }

        @Override
        public Map<String, String> labelsOf(String dictType, Collection<String> values, Long tenantId) {
            seen.add(List.copyOf(values));
            tenants.add(tenantId);
            Map<String, String> table = tables.getOrDefault(dictType, Map.of());
            Map<String, String> result = new LinkedHashMap<>();
            for (String value : values) {
                String label = table.get(value);
                if (label != null) {
                    result.put(value, label);
                }
            }
            return result;
        }
    }

    static final class MapNames implements DisplayNameProvider {
        private final String type;
        private final Map<String, String> names;
        private final List<List<String>> seen = new ArrayList<>();
        private final List<Long> tenants = new ArrayList<>();

        MapNames(String type, Map<String, String> names) {
            this.type = type;
            this.names = names;
        }

        @Override
        public String type() {
            return type;
        }

        @Override
        public Map<String, String> batchNames(Collection<String> ids, Long tenantId) {
            seen.add(List.copyOf(ids));
            tenants.add(tenantId);
            Map<String, String> result = new LinkedHashMap<>();
            for (String id : ids) {
                String name = names.get(id);
                if (name != null) {
                    result.put(id, name);
                }
            }
            return result;
        }
    }

    static final class OnlySingle implements DictLabelProvider {
        @Override
        public String labelOf(String dictType, String value, Long tenantId) {
            return "M".equals(value) ? "男" : null;
        }
    }

    static final class BrokenDict implements DictLabelProvider {
        @Override
        public String labelOf(String dictType, String value, Long tenantId) {
            throw new IllegalStateException("down");
        }

        @Override
        public Map<String, String> labelsOf(String dictType, Collection<String> values, Long tenantId) {
            throw new IllegalStateException("down");
        }
    }

    static final class FullDict implements DictLabelProvider {
        private int allCalls;
        private int batchCalls;

        @Override
        public String labelOf(String dictType, String value, Long tenantId) {
            return null;
        }

        @Override
        public Map<String, String> labelsOf(String dictType, Collection<String> values, Long tenantId) {
            batchCalls++;
            return Map.of();
        }

        @Override
        public Map<String, String> allLabels(String dictType, Long tenantId) {
            allCalls++;
            Map<String, String> labels = new LinkedHashMap<>();
            labels.put("男", "M");
            labels.put("女", "F");
            return labels;
        }
    }

    @Order(0)
    static final class PrimaryDict implements DictLabelProvider, Ordered {
        private final List<List<String>> seen = new ArrayList<>();

        @Override
        public int getOrder() {
            return 0;
        }

        @Override
        public String labelOf(String dictType, String value, Long tenantId) {
            return "M".equals(value) ? "男" : null;
        }

        @Override
        public Map<String, String> labelsOf(String dictType, Collection<String> values, Long tenantId) {
            seen.add(List.copyOf(values));
            Map<String, String> result = new LinkedHashMap<>();
            if (values.contains("M")) {
                result.put("M", "男");
            }
            return result;
        }
    }

    @Order(100)
    static final class SecondaryDict implements DictLabelProvider, Ordered {
        private final List<List<String>> seen = new ArrayList<>();

        @Override
        public int getOrder() {
            return 100;
        }

        @Override
        public String labelOf(String dictType, String value, Long tenantId) {
            return "F".equals(value) ? "女" : null;
        }

        @Override
        public Map<String, String> labelsOf(String dictType, Collection<String> values, Long tenantId) {
            seen.add(List.copyOf(values));
            Map<String, String> result = new LinkedHashMap<>();
            if (values.contains("F")) {
                result.put("F", "女");
            }
            return result;
        }
    }

    static final class RecordingCache implements TransCache {
        private final List<TransCacheKey> writes = new ArrayList<>();

        @Override
        public String get(TransCacheKey key) {
            return null;
        }

        @Override
        public void put(TransCacheKey key, String label) {
            writes.add(key);
        }

        @Override
        public void clearDict() {
        }

        @Override
        public void clearName() {
        }
    }
}

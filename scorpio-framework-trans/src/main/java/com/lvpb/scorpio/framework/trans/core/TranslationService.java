package com.lvpb.scorpio.framework.trans.core;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.page.PageResult;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import com.lvpb.scorpio.framework.trans.annotation.Translate;
import com.lvpb.scorpio.framework.trans.cache.TransCache;
import com.lvpb.scorpio.framework.trans.cache.TransCacheKey;
import com.lvpb.scorpio.framework.trans.config.ScorpioTransProperties;
import com.lvpb.scorpio.framework.trans.core.TransFieldMetaResolver.TransFieldMeta;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import com.lvpb.scorpio.framework.trans.handler.EnumTranslateHandler;
import com.lvpb.scorpio.framework.trans.spi.DictLabelProvider;
import com.lvpb.scorpio.framework.trans.spi.DisplayNameProvider;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 翻译编排门面（33 号 Q4——十二步：单趟扫描+引用清单+聚合批查+类型分派回填）。
 *
 * <p><b>三阶段</b>：扫描收集（入口分派/元数据缓存/受控递归/循环防护/归一化）→
 * 聚合批查（分组去重/缓存先行/分片批查/结果回写）→ 回填（类型分派/未知值
 * 策略/治理位）。三链路：字典（DictLabelProvider）/展示名（DisplayNameProvider）
 * /枚举（内建 handler 扫描期直译不进批查）。</p>
 *
 * <p><b>fail-open 哲学</b>（Q4/Q6/Q7 一致）：深度超限 warn 停分支、无权
 * 跳过+info 日志、Provider 异常 warn+本批按未知值处理——一切软失败不炸
 * 主查询（strict-provider-errors=true 时唯一例外）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class TranslationService {

    private static final String JDK_PREFIX_JAVA = "java.";

    /**
     * JDK 包前缀（性能边界——JDK 类不递归不翻译）
     */
    private static final String JDK_PREFIX_JDK = "jdk.";

    /**
     * 全字段反射缓存（评审 P2-1 修复——Class→实例字段清单，与元数据缓存
     * 同款性能生命线：原 collect 每次翻译 getDeclaredFields 新分配数组+
     * 重复 setAccessible，违背"缓存后零反射开销"的自我承诺）
     */
    /**
     * 全字段反射缓存（P1-26 修复：ClassValue 弱关联——防插件 VO 类静态可达
     * 阻止 ClassLoader 卸载，同 TransFieldMetaResolver 处置）
     */
    private static final ClassValue<List<Field>> INSTANCE_FIELDS_CACHE = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> fields = new ArrayList<>();
            Class<?> current = type;
            while (ObjectUtil.isNotNull(current) && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    field.setAccessible(true);
                    fields.add(field);
                }
                current = current.getSuperclass();
            }
            return List.copyOf(fields);
        }
    };

    private final ScorpioTransProperties properties;
    private final @Nullable DictLabelProvider dictProvider;
    private final Map<String, DisplayNameProvider> nameProviders;
    private final @Nullable TransCache cache;
    private final @Nullable DesensitizeService desensitizeService;

    /**
     * 构造注入。
     *
     * @param properties         配置面
     * @param dictProvider       字典 Provider（可空——无注册时字典链路全部按未知值）
     * @param nameProviders      展示名 Provider 注册表（type→Provider——装配层建表）
     * @param cache              翻译缓存（可空——cache-enabled=false 时）
     * @param desensitizeService 脱敏服务（可空——crypto 缺席时 maskType 不生效）
     */
    public TranslationService(ScorpioTransProperties properties,
                              @Nullable DictLabelProvider dictProvider,
                              List<DisplayNameProvider> nameProviders,
                              @Nullable TransCache cache,
                              @Nullable DesensitizeService desensitizeService) {
        this.properties = properties;
        this.dictProvider = dictProvider;
        Map<String, DisplayNameProvider> registry = new LinkedHashMap<>();
        for (DisplayNameProvider provider : nameProviders) {
            DisplayNameProvider previous = registry.putIfAbsent(provider.type(), provider);
            if (ObjectUtil.isNotNull(previous)) {
                // Q3 fail-fast：同 type 多实现冲突（装配期暴露）
                throw new FrameworkException(TransReason.TRANS_PROVIDER_TYPE_CONFLICT);
            }
        }
        this.nameProviders = Collections.unmodifiableMap(registry);
        this.cache = cache;
        this.desensitizeService = desensitizeService;
    }

    /**
     * 翻译入口（单对象/List/PageResult 统一——AOP 切面与手动调用共用）。
     *
     * @param result 任意结果（单对象/Iterable/PageResult/其他——其他静默跳过）
     */
    public void translate(@Nullable Object result) {
        if (ObjectUtil.isNull(result)) {
            return;
        }
        List<TransTarget> targets = new ArrayList<>();
        IdentityHashMap<Object, Boolean> visited = new IdentityHashMap<>();
        if (result instanceof PageResult<?> page) {
            collectAll(page.getList(), 0, visited, targets);
        } else if (result instanceof Iterable<?> iterable) {
            collectAll(iterable, 0, visited, targets);
        } else {
            collect(result, 0, visited, targets);
        }
        if (!targets.isEmpty()) {
            dispatchAndFill(targets);
        }
    }

    // ==================== 第一阶段：扫描收集 ====================

    private void collectAll(@Nullable Iterable<?> beans, int depth,
                            IdentityHashMap<Object, Boolean> visited, List<TransTarget> targets) {
        if (ObjectUtil.isNull(beans)) {
            return;
        }
        for (Object bean : beans) {
            collect(bean, depth, visited, targets);
        }
    }

    private void collect(@Nullable Object bean, int depth,
                         IdentityHashMap<Object, Boolean> visited, List<TransTarget> targets) {
        if (ObjectUtil.isNull(bean) || depth > properties.getMaxDepth()) {
            if (ObjectUtil.isNotNull(bean)) {
                // Q4 fail-open：深度超限 warn 停分支（其余字段正常翻）
                log.warn("[scorpio][trans] 嵌套深度超上限停止递归: depth={} max={} class={}",
                        depth, properties.getMaxDepth(), bean.getClass().getSimpleName());
            }
            return;
        }
        if (visited.containsKey(bean)) {
            return; // 循环防护（IdentityHashMap）
        }
        Class<?> clazz = bean.getClass();
        if (clazz.isRecord() || isJdkClass(clazz)) {
            return; // record 不翻译（Q2）+ JDK 类不递归（性能边界）
        }
        Translate classAnnotation = clazz.getAnnotation(Translate.class);
        if (ObjectUtil.isNull(classAnnotation) || !classAnnotation.enabled()) {
            return;
        }
        visited.put(bean, Boolean.TRUE);
        for (TransFieldMeta meta : TransFieldMetaResolver.resolve(clazz)) {
            collectField(bean, meta, depth, visited, targets);
        }
        // 嵌套递归覆盖全部字段（Q4——独立嵌套字段[order.detail 等]也是递归入口，
        // 不只 @TranslateField 字段；字段类型或集合元素类型是 @Translate 类才进入；
        // 字段清单经 INSTANCE_FIELDS_CACHE 缓存——评审 P2-1）
        for (Field field : instanceFieldsOf(clazz)) {
            try {
                recurseNested(field.get(bean), depth, visited, targets);
            } catch (IllegalAccessException ignored) {
                // 字段读取失败跳过（嵌套遍历尽力而为）
            }
        }
    }

    /**
     * 实例字段清单（缓存优先——static 已过滤，setAccessible 已就绪）。
     *
     * @param clazz 目标类
     * @return 实例字段清单（沿继承链含父类）
     */
    private static List<Field> instanceFieldsOf(Class<?> clazz) {
        // ClassValue.get 即按需计算（computeValue 已内置清单构建逻辑）
        return INSTANCE_FIELDS_CACHE.get(clazz);
    }

    private void collectField(Object bean, TransFieldMeta meta, int depth,
                              IdentityHashMap<Object, Boolean> visited, List<TransTarget> targets) {
        try {
            // Q6 权限前置（收集期拦截——无权不收集 target 不动）
            if (!hasFieldPermission(meta)) {
                log.info("[scorpio][trans] 字段翻译无权限跳过: field={} code={} tenant={} user={}",
                        meta.targetName(), meta.permissionCode(),
                        TenantContext.getTenantId(), UserContext.getUserId());
                return;
            }
            Object rawValue = meta.sourceField().get(bean);
            if (ObjectUtil.isNull(rawValue)) {
                return; // 源值 null 不翻译（target 保持原状）
            }
            // 枚举链路：扫描期直译（本地反射零依赖不进批查）
            if (meta.isEnumRoute()) {
                translateEnum(bean, meta, rawValue);
                return;
            }
            // 字典/展示名链路：归一化收集（Q2 模型）
            TransTarget target = TransTarget.of(bean, meta, rawValue);
            if (!target.sourceValues().isEmpty()) {
                targets.add(target);
            }
            // 受控递归：字段类型或集合元素类型是 @Translate 类才进入（Q4 第③步）
            recurseNested(rawValue, depth, visited, targets);
        } catch (IllegalAccessException e) {
            log.warn("[scorpio][trans] 字段读取失败（跳过）: {}.{}",
                    bean.getClass().getSimpleName(), meta.sourceField().getName(), e);
        }
    }

    /**
     * 嵌套递归（字段值/集合元素是 @Translate 类才进入——非翻译类不碰）。
     */
    private void recurseNested(Object rawValue, int depth,
                               IdentityHashMap<Object, Boolean> visited, List<TransTarget> targets) {
        if (ObjectUtil.isNull(rawValue)) {
            return; // null 字段/元素直接跳过（全字段遍历必遇 null）
        }
        if (rawValue instanceof Iterable<?> iterable) {
            for (Object element : iterable) {
                if (ObjectUtil.isNotNull(element) && isTranslateClass(element.getClass())) {
                    collect(element, depth + 1, visited, targets);
                }
            }
            return;
        }
        if (rawValue.getClass().isArray() && !rawValue.getClass().getComponentType().isPrimitive()) {
            int length = java.lang.reflect.Array.getLength(rawValue);
            for (int i = 0; i < length; i++) {
                Object element = java.lang.reflect.Array.get(rawValue, i);
                if (ObjectUtil.isNotNull(element) && isTranslateClass(element.getClass())) {
                    collect(element, depth + 1, visited, targets);
                }
            }
            return;
        }
        if (isTranslateClass(rawValue.getClass())) {
            collect(rawValue, depth + 1, visited, targets);
        }
    }

    private boolean isTranslateClass(Class<?> clazz) {
        return !isJdkClass(clazz) && ObjectUtil.isNotNull(clazz.getAnnotation(Translate.class));
    }

    private boolean isJdkClass(Class<?> clazz) {
        String name = clazz.getName();
        return name.startsWith(JDK_PREFIX_JAVA) || name.startsWith(JDK_PREFIX_JDK);
    }

    // ==================== 第二阶段：聚合批查 ====================

    private void dispatchAndFill(List<TransTarget> targets) {
        // 按 providerKey+type 分组去重（Q4 第⑥步——100 订单的 100 个 userId 一次批查）
        Map<String, List<TransTarget>> dictGroups = new LinkedHashMap<>();
        Map<String, List<TransTarget>> nameGroups = new LinkedHashMap<>();
        for (TransTarget target : targets) {
            if (target.meta().isDict()) {
                dictGroups.computeIfAbsent(target.meta().dictType(), k -> new ArrayList<>()).add(target);
            } else {
                nameGroups.computeIfAbsent(target.meta().type(), k -> new ArrayList<>()).add(target);
            }
        }
        for (Map.Entry<String, List<TransTarget>> entry : dictGroups.entrySet()) {
            Map<String, String> labels = batchQueryDict(entry.getKey(), entry.getValue());
            fillTargets(entry.getValue(), labels);
        }
        for (Map.Entry<String, List<TransTarget>> entry : nameGroups.entrySet()) {
            Map<String, String> names = batchQueryNames(entry.getKey(), entry.getValue());
            fillTargets(entry.getValue(), names);
        }
    }

    /**
     * 字典批查（缓存先行→miss 聚批→分片批查→结果回写）。
     */
    private Map<String, String> batchQueryDict(String dictType, List<TransTarget> targets) {
        Set<String> values = collectValues(targets);
        Map<String, String> result = new LinkedHashMap<>();
        if (ObjectUtil.isNull(dictProvider)) {
            return result; // 无 Provider：全按未知值（Q7 策略处理）
        }
        // 缓存先行（Q4 第⑦步——命中不进批）
        Set<String> missValues = new LinkedHashSet<>();
        Long tenantId = TenantContext.getTenantId();
        for (String value : values) {
            String cached = ObjectUtil.isNull(cache) ? null : cache.get(TransCacheKey.ofDict(tenantId, dictType, value));
            if (ObjectUtil.isNotNull(cached)) {
                result.put(value, cached);
            } else {
                missValues.add(value);
            }
        }
        if (missValues.isEmpty()) {
            return result;
        }
        // 分片批查（Q4 第⑧步——IN 查询 SQL 代价拐点 1000）
        for (List<String> batch : partition(missValues, properties.getMaxBatchSize())) {
            try {
                Map<String, String> batchResult = dictProvider.labelsOf(dictType, batch);
                result.putAll(batchResult);
                // 结果写回缓存（Q4 第⑨步）
                if (ObjectUtil.isNotNull(cache)) {
                    batchResult.forEach((value, label) ->
                            cache.put(TransCacheKey.ofDict(tenantId, dictType, value), label));
                }
            } catch (Exception e) {
                handleProviderError("dict", dictType, batch.size(), e);
            }
        }
        return result;
    }

    /**
     * 展示名批查（同款三步——Provider 见 miss 值）。
     */
    private Map<String, String> batchQueryNames(String type, List<TransTarget> targets) {
        Set<String> values = collectValues(targets);
        Map<String, String> result = new LinkedHashMap<>();
        DisplayNameProvider provider = nameProviders.get(type);
        if (ObjectUtil.isNull(provider)) {
            log.warn("[scorpio][trans] 展示名 Provider 未注册: type={}", type);
            return result;
        }
        Set<String> missValues = new LinkedHashSet<>();
        Long tenantId = TenantContext.getTenantId();
        for (String value : values) {
            String cached = ObjectUtil.isNull(cache) ? null : cache.get(TransCacheKey.ofName(tenantId, type, value));
            if (ObjectUtil.isNotNull(cached)) {
                result.put(value, cached);
            } else {
                missValues.add(value);
            }
        }
        if (missValues.isEmpty()) {
            return result;
        }
        for (List<String> batch : partition(missValues, properties.getMaxBatchSize())) {
            try {
                Map<String, String> batchResult = provider.batchNames(batch);
                result.putAll(batchResult);
                if (ObjectUtil.isNotNull(cache)) {
                    batchResult.forEach((value, name) ->
                            cache.put(TransCacheKey.ofName(tenantId, type, value), name));
                }
            } catch (Exception e) {
                handleProviderError("name", type, batch.size(), e);
            }
        }
        return result;
    }

    private void handleProviderError(String providerKind, String type, int batchSize, Exception e) {
        if (properties.isStrictProviderErrors()) {
            // Q7 strict：强一致场景逃生口（C 端禁用）
            throw new FrameworkException(TransReason.TRANS_PROVIDER_FAILED);
        }
        // Q7 fail-open：结构化 warn + 本批按未知值（不炸主查询）
        log.warn("[scorpio][trans] Provider 批查失败（本批按未知值策略）: provider={} type={} batchSize={} error={}",
                providerKind, type, batchSize, e.getMessage());
    }

    // ==================== 第三阶段：回填 ====================

    private void fillTargets(List<TransTarget> targets, Map<String, String> labels) {
        for (TransTarget target : targets) {
            try {
                fillTarget(target, labels);
            } catch (Exception e) {
                log.warn("[scorpio][trans] 回填失败（跳过）: field={}", target.meta().targetName(), e);
            }
        }
    }

    /**
     * 单锚回填（类型分派+未知值策略+脱敏）。
     */
    private void fillTarget(TransTarget target, Map<String, String> labels) throws Exception {
        TransFieldMeta meta = target.meta();
        Field targetField = meta.targetField();
        List<String> sourceValues = target.sourceValues();
        // 逐值解析（未知值按策略 Q7）
        List<String> resolved = new ArrayList<>(sourceValues.size());
        for (String value : sourceValues) {
            String label = labels.get(value);
            resolved.add(resolveUnknown(value, label));
        }
        // 类型分派回填（Q2：String→拼接；Collection→逐元素保序）
        Object filled;
        if (Collection.class.isAssignableFrom(targetField.getType())) {
            filled = new ArrayList<>(resolved);
        } else if (sourceValues.size() == 1 && ObjectUtil.isNull(resolved.getFirst())) {
            // 单值 NULL 策略（评审 P1-2 修复）：显式置 null——原实现经
            // filter(nonNull).joining("") 回填空串，NULL 与 EMPTY 在单值
            // String 场景无差别（四态实为三态）
            filled = null;
        } else {
            // 多值拼接：String.join 遇 null 元素输出 "null" 字面量——NULL 策略
            // 多值场景先过滤（跳过项语义——null 元素不进拼接）
            String separator = meta.joinSeparator().isEmpty() ? "" : meta.joinSeparator();
            filled = resolved.stream().filter(Objects::nonNull)
                    .collect(Collectors.joining(separator));
        }
        // Q6 脱敏（mask-enabled 开+maskType 配+服务在场——回填前）
        if (filled instanceof String text && properties.isMaskEnabled()
                && !meta.maskType().isEmpty() && ObjectUtil.isNotNull(desensitizeService)) {
            filled = desensitizeService.desensitize(meta.maskType(), text);
        }
        targetField.set(target.bean(), filled);
    }

    /**
     * 未知值策略（Q7 四态——单值与多值语义统一：NULL 多值跳过项）。
     */
    private String resolveUnknown(String value, @Nullable String label) {
        if (ObjectUtil.isNotNull(label)) {
            return label;
        }
        return switch (properties.getUnknownValuePolicy()) {
            case KEEP_VALUE -> value;          // 缺省：原值占位（脏数据页面可见）
            case NULL -> null;                  // 多值拼接时 String.join 跳过 null 项
            case EMPTY -> "";
            case PLACEHOLDER -> properties.getPlaceholderText();
        };
    }

    // ==================== 枚举直译 ====================

    private void translateEnum(Object bean, TransFieldMeta meta, Object rawValue) throws IllegalAccessException {
        Object filled;
        if (rawValue instanceof Iterable<?> iterable) {
            List<String> labels = new ArrayList<>();
            for (Object element : iterable) {
                if (ObjectUtil.isNotNull(element)) {
                    labels.add(EnumTranslateHandler.labelOfValue(element));
                }
            }
            if (Collection.class.isAssignableFrom(meta.targetField().getType())) {
                filled = labels;
            } else {
                filled = String.join(meta.joinSeparator().isEmpty() ? "" : meta.joinSeparator(), labels);
            }
        } else {
            String label = EnumTranslateHandler.labelOfValue(rawValue);
            filled = label;
        }
        // 枚举直译同走脱敏（治理位一致性）
        if (filled instanceof String text && properties.isMaskEnabled()
                && !meta.maskType().isEmpty() && ObjectUtil.isNotNull(desensitizeService)) {
            filled = desensitizeService.desensitize(meta.maskType(), text);
        }
        meta.targetField().set(bean, filled);
    }

    // ==================== 工具 ====================

    private Set<String> collectValues(List<TransTarget> targets) {
        Set<String> values = new LinkedHashSet<>();
        for (TransTarget target : targets) {
            values.addAll(target.sourceValues());
        }
        return values;
    }

    private List<List<String>> partition(Set<String> values, int maxSize) {
        List<List<String>> partitions = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (String value : values) {
            current.add(value);
            if (current.size() >= Math.max(maxSize, 1)) {
                partitions.add(current);
                current = new ArrayList<>();
            }
        }
        if (!current.isEmpty()) {
            partitions.add(current);
        }
        return partitions;
    }

    /**
     * Q6 权限判定（permission-enabled 开+码非空+无权 → false）。
     * 依据 UserInfo 权限/角色快照做软门控（非 Sa-Token 注解通道）。
     */
    private boolean hasFieldPermission(TransFieldMeta meta) {
        if (!properties.isPermissionEnabled() || meta.permissionCode().isEmpty()) {
            return true;
        }
        var permissions = UserContext.getPermissions();
        if (permissions != null
                && (permissions.contains(CommonConstants.PERMISSION_ALL)
                || permissions.contains(meta.permissionCode()))) {
            return true;
        }
        var roleKeys = UserContext.getRoleKeys();
        return roleKeys != null && roleKeys.contains(CommonConstants.ROLE_SUPER_ADMIN);
    }
}

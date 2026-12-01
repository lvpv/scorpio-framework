package com.lvpb.scorpio.framework.datapermission.core;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.datapermission.config.ScorpioDatapermissionProperties;
import com.lvpb.scorpio.framework.datapermission.enums.DataScopeType;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeConfigProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopePredicateProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeTableConfig;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeUserProvider;
import com.lvpb.scorpio.framework.datapermission.spi.OrgClosureProvider;
import com.lvpb.scorpio.framework.datapermission.spi.RegionProvider;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.schema.Table;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 数据权限处理器（19 号规格核心——MP 官方 MultiDataPermissionHandler 实现）
 *
 * <p><b>挂载</b>：MP 官方 DataPermissionInterceptor 按 Table 回调本 handler——
 * SELECT/UPDATE/DELETE 三语句自动全覆盖（processSelect/processUpdate/processDelete
 * 官方内建；count 包裹/JOIN 多表/别名处理官方处理——19 号 Q5 写守卫零额外代码）。</p>
 *
 * <p><b>主流程</b>（每表一次）：</p>
 * <ol>
 *   <li>跳过通道检查（Q3-B：@IgnoreDataScope 的 ThreadLocal）</li>
 *   <li>表配置查询（未配置 → DENY/WARN 策略——06 号宪法默认 DENY）</li>
 *   <li>用户上下文构建（匿名 → fail-closed 拒绝；UserInfo → 一次构建请求内复用）</li>
 *   <li>范围集并集聚合（DataScopeSet——ALL 短路 / 空→SELF 兜底 / 多范围 OR）</li>
 *   <li>逐范围构建谓词（内置 7 值 + SPI 100+ 委派）+ 缺列降级链（Q3-A）</li>
 * </ol>
 *
 * <p><b>Q3-A 降级链</b>：某范围缺列 → 降级 SELF + ERROR 告警（含表名/缺列/降级）；
 * SELF 列也缺 → fail-closed 拒绝（不可再降）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class DataScopeHandler implements MultiDataPermissionHandler {

    private static final String SAFE_COLUMN = "^[A-Za-z_][A-Za-z0-9_]{0,63}$";

    private final DataScopeConfigProvider configProvider;
    private final DataScopeUserProvider userProvider;
    private final OrgClosureProvider orgClosureProvider;
    private final RegionProvider regionProvider;
    private final Map<Integer, DataScopePredicateProvider> customProviders;
    private final ScorpioDatapermissionProperties properties;

    /**
     * 构造注入。
     *
     * @param configProvider    表配置 SPI（S-Fail）
     * @param userProvider      用户范围 SPI（S-Fail）
     * @param orgClosureProvider 部门子树 SPI（S-Fail）
     * @param regionProvider    区划子树 SPI（S-Fail）
     * @param customProviders   自定义码 Provider 集（容器收集——可空集合法）
     * @param properties        配置面
     */
    public DataScopeHandler(DataScopeConfigProvider configProvider,
                            DataScopeUserProvider userProvider,
                            OrgClosureProvider orgClosureProvider,
                            RegionProvider regionProvider,
                            List<DataScopePredicateProvider> customProviders,
                            ScorpioDatapermissionProperties properties) {
        this.configProvider = configProvider;
        this.userProvider = userProvider;
        this.orgClosureProvider = orgClosureProvider;
        this.regionProvider = regionProvider;
        this.customProviders = ObjectUtil.isNull(customProviders) ? Map.of() : customProviders.stream()
                .collect(Collectors.toMap(DataScopePredicateProvider::scopeCode,
                        Function.identity(), (a, b) -> b));
        this.properties = properties;
    }

    /**
     * MP 按表回调（官方对 SELECT/UPDATE/DELETE 的每张表各调一次）。
     *
     * @param table             目标表（含别名）
     * @param where             原条件
     * @param mappedStatementId Mapper 方法全限定名（日志用）
     * @return 追加范围条件后的 WHERE（null=不改写——含 DENY 拒绝场景抛错）
     */
    @Override
    public @Nullable Expression getSqlSegment(@NonNull Table table, @Nullable Expression where,
                                              @NonNull String mappedStatementId) {
        // ① 跳过通道（Q3-B：@IgnoreDataScope AOP 维护的 ThreadLocal）
        if (DataScopeIgnoreContext.isSkip()) {
            return where;
        }
        String tableName = table.getName().toLowerCase();
        String alias = ObjectUtil.isNotNull(table.getAlias()) ? table.getAlias().getName() : tableName;

        // ② 表配置（未配置 → 策略处理）
        DataScopeTableConfig config = configProvider.findByTableName(tableName);
        if (ObjectUtil.isNull(config)) {
            if (properties.getUnconfiguredTablePolicy()
                    == ScorpioDatapermissionProperties.UnconfiguredPolicy.DENY) {
                // 06 号宪法：默认拒绝（生产红线——"永不默认放行"）
                log.error("[scorpio] 数据权限 DENY：表 {} 未配置（mapper={}）——"
                        + "请在 DataScopeConfigProvider 登记或配置 WARN 策略", tableName, mappedStatementId);
                throw new BusinessException(CoreExceptionCode.FORBIDDEN);
            }
            // WARN 兼容模式（开发期）：放行 + 单表一次告警
            log.warn("[scorpio] 数据权限 WARN：表 {} 未配置，按兼容策略放行（生产请改 DENY）——mapper={}",
                    tableName, mappedStatementId);
            return where;
        }

        // ③ 用户上下文（同请求构建一次——ThreadLocal 缓存；匿名 → Q3-B fail-closed）
        DataScopeContext context = currentContext();
        if (context.isAnonymous()) {
            log.error("[scorpio] 数据权限 fail-closed：表 {} 已配置但无登录用户上下文（mapper={}）——"
                    + "内部任务请显式 @IgnoreDataScope 跳过", tableName, mappedStatementId);
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED);
        }

        // ④ 范围集并集聚合（19 号核心裁决：DataScopeSet）
        List<DataScopeUserProvider.DataScope> scopes = resolveScopes(context);
        if (scopes.stream().map(DataScopeUserProvider.DataScope::code)
                .filter(ObjectUtil::isNotNull)
                .anyMatch(code -> code == DataScopeType.ALL.getCode())) {
            // ALL 短路直通（任一角色含全部即全量——并集语义）
            return where;
        }

        // ⑤ 逐范围构建谓词（OR 并集）
        Expression scopeCondition = buildUnion(scopes, context, config, alias);
        if (ObjectUtil.isNull(scopeCondition)) {
            return where;
        }
        // 与原条件 AND 连接（官方契约：返回追加后的 WHERE）
        if (ObjectUtil.isNull(where)) {
            return scopeCondition;
        }
        return new net.sf.jsqlparser.expression.operators.conditional.AndExpression(where, scopeCondition);
    }

    /**
     * 范围集解析（用户 SPI + SELF 兜底 + 请求级缓存）。
     */
    private List<DataScopeUserProvider.DataScope> resolveScopes(DataScopeContext context) {
        if (ObjectUtil.isNotNull(context.scopes())) {
            return context.scopes();
        }
        List<DataScopeUserProvider.DataScope> scopes = userProvider.loadScopes(context.userId());
        if (scopes.isEmpty()) {
            // 09 号需求 1：无任何范围 → SELF 兜底
            scopes = List.of(new DataScopeUserProvider.DataScope(DataScopeType.SELF.getCode(), null, null));
        }
        return scopes;
    }

    /**
     * 并集聚合：多范围 OR 拼接（19 号 Q1 裁决——谓词并集非 min 取宽）。
     */
    @Nullable
    private Expression buildUnion(List<DataScopeUserProvider.DataScope> scopes,
                                  DataScopeContext context, DataScopeTableConfig config, String alias) {
        List<Expression> conditions = new ArrayList<>();
        for (DataScopeUserProvider.DataScope scope : scopes) {
            Expression single = buildSingle(scope, context, config, alias);
            if (ObjectUtil.isNotNull(single)) {
                conditions.add(single);
            }
        }
        if (CollUtil.isEmpty(conditions)) {
            return null;
        }
        Expression union = conditions.getFirst();
        for (int i = 1; i < conditions.size(); i++) {
            union = new OrExpression(union, conditions.get(i));
        }
        return new net.sf.jsqlparser.expression.Parenthesis(union);
    }

    /**
     * 单范围谓词构建（内置 7 值 + SPI 100+ 委派 + Q3-A 降级链）。
     */
    @Nullable
    private Expression buildSingle(DataScopeUserProvider.DataScope scope,
                                   DataScopeContext context, DataScopeTableConfig config, String alias) {
        Integer code = scope.code();
        DataScopeType type = DataScopeType.fromCode(code);
        if (ObjectUtil.isNull(type)) {
            // 100+ 业务自定义码 → SPI 委派（未注册码 fail-closed 告警恒假）
            return buildCustom(code, context, config, alias);
        }
        // Q3-A 降级链：先经 requireColumn 解析本范围可用列——降级发生时（返回的是 SELF 列）
        // 统一改走 SELF 等值语义（修复点：原实现降级后仍在原类型分支拼条件，如 ORG 缺列
        // 降级却拼 IN orgIds——语义错位，2026-11-01 单测实测暴露）
        String resolved = resolveColumn(type, config);
        if (ObjectUtil.isNull(resolved)) {
            // 本范围列未配置且 SELF 列可用 → 降级 SELF（19 号 Q3-A 用户裁决）
            log.error("[scorpio] 数据权限配置缺陷降级：表 {} 范围[{}]缺列，已降级按[本人]范围执行——请补配置",
                    config.tableName(), type.getDescription());
            String selfColumn = config.userIdColumn();
            return SqlPredicate.equals(selfColumn, context.userId())
                    .toExpression(qualified(alias, selfColumn));
        }
        return switch (type) {
            // 19 号 Q2 裁决：TENANT_ALL=本租户（tenant_id=当前上下文租户）——不是
            // "全部租户"。平台管理员（上下文租户=PLATFORM_TENANT_ID）持本范围时
            // 只能看到平台自身数据（tenant_id=1），业务租户数据不在其列——要看全
            // 租户须配 ALL（并集短路直通，见上方 anyMatch 短路）。此语义为有意
            // 设计（与 tenant 模块职责切分：跨租户管理视图走 ALL 或业务层自建），
            // 41 号评审登记"平台管理员视图全空"实为语义误读，此处澄清不改变行为。
            case TENANT_ALL -> SqlPredicate.equals(resolved, context.tenantId())
                    .toExpression(qualified(alias, resolved));
            case SELF -> SqlPredicate.equals(resolved, context.userId())
                    .toExpression(qualified(alias, resolved));
            case ORG -> buildOrg(context, resolved, alias, false, config);
            case ORG_AND_CHILD -> buildOrg(context, resolved, alias, true, config);
            case CUSTOM_ORG -> buildCustomOrg(scope, resolved, config, alias);
            case REGION -> buildRegion(context, resolved, config, alias);
            case ALL -> null; // 已在短路处理
        };
    }

    /**
     * ORG / ORG_AND_CHILD（Q1 裁决：子树经 OrgClosureProvider 谓词对象）。
     */
    @Nullable
    private Expression buildOrg(DataScopeContext context, String column,
                                String alias, boolean includeChild, DataScopeTableConfig config) {
        if (ObjectUtil.isNull(context.orgIds()) || context.orgIds().isEmpty()) {
            // 无部门：恒假（fail-safe——对齐 forge 无组织语义）
            return alwaysFalse();
        }
        if (includeChild) {
            SqlPredicate predicate = orgClosureProvider.buildOrgSubtreePredicate(context.orgIds(), column);
            return predicate.toExpression(qualified(alias, column));
        }
        return SqlPredicate.in(column, context.orgIds()).toExpression(qualified(alias, column));
    }

    /**
     * CUSTOM_ORG（自定义部门明细）。
     */
    @Nullable
    private Expression buildCustomOrg(DataScopeUserProvider.DataScope scope,
                                       String column, DataScopeTableConfig config, String alias) {
        if (ObjectUtil.isNull(scope.customOrgIds()) || scope.customOrgIds().isEmpty()) {
            log.warn("[scorpio] CUSTOM_ORG 范围无部门明细，恒假兜底");
            return alwaysFalse();
        }
        return SqlPredicate.in(column, scope.customOrgIds()).toExpression(qualified(alias, column));
    }

    /**
     * REGION（Q6 裁决完整内置：省级放行 + 市级及以下 IN 集合——深度由 RegionProvider 自答）。
     */
    @Nullable
    private Expression buildRegion(DataScopeContext context, String column,
                                   DataScopeTableConfig config, String alias) {
        if (StrUtil.isBlank(context.regionCode())) {
            log.warn("[scorpio] REGION 范围用户无区划编码，恒假兜底: userId={}", context.userId());
            return alwaysFalse();
        }
        // 省级（level=1）放行——等同全部（19 号 Q6：forge 生产验证语义）
        if (Integer.valueOf(1).equals(context.regionLevel())) {
            return null;
        }
        java.util.Set<String> codes = regionProvider.loadDescendantCodes(
                context.regionCode(), context.regionLevel());
        if (codes.isEmpty()) {
            return alwaysFalse();
        }
        return SqlPredicate.in(column, codes).toExpression(qualified(alias, column));
    }

    /**
     * 100+ 自定义码委派（DataScopePredicateProvider）。
     */
    @Nullable
    private Expression buildCustom(int code, DataScopeContext context,
                                   DataScopeTableConfig config, String alias) {
        DataScopePredicateProvider provider = customProviders.get(code);
        if (ObjectUtil.isNull(provider)) {
            log.error("[scorpio] 自定义范围码 {} 未注册 Provider——恒假兜底（表={}）",
                    code, config.tableName());
            return alwaysFalse();
        }
        SqlPredicate predicate = provider.buildPredicate(context.userId(),
                StrUtil.blankToDefault(config.userIdColumn(), ""), config);
        if (ObjectUtil.isNull(predicate)) {
            return alwaysFalse();
        }
        return predicate.toExpression(qualified(alias, config.userIdColumn()));
    }

    /**
     * 解析本范围可用列（Q3-A 降级链前置）。
     *
     * @return 有效列名；null=本范围缺列但 SELF 列可用（降级语义，由调用方统一处理）；
     *         SELF 列也缺时直接抛 CONFIG_COLUMN_MISSING（不可再降）
     */
    @Nullable
    private String resolveColumn(DataScopeType type, DataScopeTableConfig config) {
        String column = switch (type) {
            case TENANT_ALL -> config.tenantIdColumn();
            case SELF -> config.userIdColumn();
            case ORG, ORG_AND_CHILD, CUSTOM_ORG -> config.orgIdColumn();
            case REGION -> config.regionCodeColumn();
            case ALL -> null;
        };
        if (ObjectUtil.isNotNull(column) && !column.isBlank() && column.matches(SAFE_COLUMN)) {
            return column;
        }
        if (ObjectUtil.isNotNull(column) && !column.matches(SAFE_COLUMN)) {
            // 非法标识符（防注入红线）→ fail-closed 恒假
            log.error("[scorpio] 数据权限列配置非法标识符：表 {} 列名 {}——恒假兜底",
                    config.tableName(), column);
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        // 本范围列缺失：SELF 列可用 → 降级（返回 null）；也缺 → fail-closed
        String selfColumn = config.userIdColumn();
        if (ObjectUtil.isNull(selfColumn) || selfColumn.isBlank() || !selfColumn.matches(SAFE_COLUMN)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        return null;
    }

    /**
     * 限定列名（alias.column）。
     *
     * @param alias  表别名（可空——无别名场景直用列名）
     * @param column 已校验的列名（resolveColumn 产出——非空）
     * @return 带别名的完整列名（alias.column）
     */
    private String qualified(@Nullable String alias, @NonNull String column) {
        return StrUtil.isBlank(alias) ? column : alias + "." + column;
    }

    /**
     * 恒假（1=0——fail-safe 兜底）。
     */
    private Expression alwaysFalse() {
        return new net.sf.jsqlparser.expression.operators.relational.EqualsTo(
                new net.sf.jsqlparser.expression.LongValue(1),
                new net.sf.jsqlparser.expression.LongValue(0));
    }

    /**
     * 当前用户上下文（请求级缓存——同请求多表复用；UserInfo 缺席=匿名）。
     */
    private DataScopeContext currentContext() {
        var user = UserContext.getUser();
        if (ObjectUtil.isNull(user) || ObjectUtil.isNull(user.getUserId())) {
            return DataScopeContext.anonymous();
        }
        // 请求级缓存（同请求多表回调共享一次范围集查询——Q8 热路径优化）
        DataScopeContext cached = DataScopeIgnoreContext.currentScopeContext();
        if (ObjectUtil.isNotNull(cached) && cached.userId().equals(user.getUserId())) {
            return cached;
        }
        DataScopeContext context = DataScopeContext.builder()
                .userId(user.getUserId())
                .tenantId(user.getTenantId())
                .orgIds(user.getOrgIds())
                .regionCode(user.getRegionCode())
                .regionLevel(user.getRegionLevel())
                .build();
        DataScopeIgnoreContext.cacheScopeContext(context);
        return context;
    }
}

package com.lvpb.scorpio.framework.tenant.handler;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lvpb.scorpio.framework.tenant.annotation.SelfManagedTenant;
import com.lvpb.scorpio.framework.tenant.entity.TenantEntity;
import com.lvpb.scorpio.framework.tenant.entity.TenantLogicDeleteEntity;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * 租户表扫描器——继承判定法的载体（16 号规格 Q-T04②）
 *
 * <p><b>声明即改写</b>：启动期（单例就绪后）扫描 MP 全部实体注册表，
 * 收集"继承租户基类（TenantEntity/TenantLogicDeleteEntity）"的实体表名集合，
 * {@code ScorpioTenantLineHandler.ignoreTable} 以此判定改写范围——
 * 全局表（字典/配置）不继承基类天然忽略，<b>零 ignore 清单配置面</b>。</p>
 *
 * <p><b>启动 WARN 兜底</b>（吸收 Forge 动态探测的唯一优点为启动期防呆）：
 * 实体含 tenantId 字段却未继承租户基类 → WARN 提示（防"建了列忘继承"的
 * 静默 fail-open——比 Forge 运行期静默跳过安全一个量级）。有意自管租户的
 * 设计形态（关系表/Store 实现/联合主键）可加 {@code @SelfManagedTenant}
 * 显式声明静音——注解不改变行级改写行为，仅消除误报。</p>
 *
 * @author lvpb
 */
public class TenantEntityTableScanner implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(TenantEntityTableScanner.class);

    /**
     * 租户表名集合（小写口径——SQL 表名匹配不敏感大小写）
     */
    private volatile Set<String> tenantTables = new HashSet<>();

    /**
     * 单例就绪后扫描（实体注册表此时完整）。
     */
    @Override
    public void afterSingletonsInstantiated() {
        Set<String> tables = new HashSet<>();
        for (TableInfo tableInfo : TableInfoHelper.getTableInfos()) {
            Class<?> entityClass = tableInfo.getEntityType();
            if (ObjectUtil.isNull(entityClass)) {
                continue;
            }
            if (TenantEntity.class.isAssignableFrom(entityClass)
                    || TenantLogicDeleteEntity.class.isAssignableFrom(entityClass)) {
                tables.add(StrUtil.nullToEmpty(tableInfo.getTableName()).toLowerCase(Locale.ROOT));
            } else if (hasTenantIdField(tableInfo)) {
                SelfManagedTenant selfManaged = entityClass.getAnnotation(SelfManagedTenant.class);
                if (ObjectUtil.isNull(selfManaged)) {
                    log.warn("[scorpio] 实体 {} 含 tenantId 字段但未继承租户基类（TenantEntity/TenantLogicDeleteEntity）"
                            + "——该表不参与租户行级改写，如需隔离请修正继承关系"
                            + "；若为有意自管（关系表/Store 实现/联合主键），请加 @SelfManagedTenant 显式声明 [表: {}]",
                            entityClass.getName(), tableInfo.getTableName());
                } else {
                    // 设计形态的自管租户——静音 WARN，原因走 debug 便于巡检
                    log.debug("[scorpio] 实体 {} 自管租户（@SelfManagedTenant）：{} [表: {}]",
                            entityClass.getName(), StrUtil.nullToEmpty(selfManaged.value()),
                            tableInfo.getTableName());
                }
            }
        }
        this.tenantTables = tables;
        log.info("[scorpio] 租户行级改写范围：{} 张租户表（继承判定）", tables.size());
    }

    /**
     * 表是否参与租户改写（继承判定：在集合中即改写）。
     *
     * @param tableName SQL 中的表名（非 null）
     * @return true 表示参与（需追加 tenant_id 条件）
     */
    public boolean isTenantTable(@NonNull String tableName) {
        String normalized = normalize(tableName);
        return !StrUtil.isEmpty(normalized) && tenantTables.contains(normalized);
    }

    /**
     * SQL 表名归一化（去别名前缀/去反引号/小写）。
     *
     * @param tableName 原始表名
     * @return 归一化表名
     */
    @Nullable
    private String normalize(String tableName) {
        String name = tableName.trim().toLowerCase(Locale.ROOT);
        // 去可能的引号包裹（MySQL 反引号/标准双引号）
        name = name.replace("`", "").replace("\"", "");
        return name;
    }

    /**
     * 实体是否含 tenantId 字段（WARN 兜底判定）。
     *
     * @param tableInfo 实体元数据
     * @return true 表示含字段
     */
    private boolean hasTenantIdField(TableInfo tableInfo) {
        for (TableFieldInfo field : tableInfo.getFieldList()) {
            if ("tenantId".equals(field.getProperty())) {
                return true;
            }
        }
        return false;
    }
}

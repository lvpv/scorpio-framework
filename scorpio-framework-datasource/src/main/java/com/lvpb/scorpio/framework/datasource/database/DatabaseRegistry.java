package com.lvpb.scorpio.framework.datasource.database;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.annotation.DbType;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datasource.exception.DataSourceReason;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 数据库注册中心 —— 管理所有已注册的 {@link AbstractDatabase} 实现
 *
 * <p>注册优先级：
 * <ol>
 *   <li>用户通过 Spring Bean 自定义注册的 AbstractDatabase（优先级最高）</li>
 *   <li>框架内置的 AbstractDatabase 实现</li>
 * </ol>
 *
 * <p>查找方式：
 * <ul>
 *   <li>按 {@link DbType} 精确查找</li>
 *   <li>按 JDBC URL 自动识别数据库类型</li>
 * </ul>
 *
 * @author lvpb
 * @date 2026-09-08
 */
public final class DatabaseRegistry {

    private DatabaseRegistry() {
    }


    /** 内置数据库实现（DbType → AbstractDatabase） */
    private static final Map<DbType, AbstractDatabase> BUILTIN_DBS = new ConcurrentHashMap<>();

    /** 用户自定义数据库实现（DbType → AbstractDatabase，优先级高于内置） */
    private static final Map<DbType, AbstractDatabase> CUSTOM_DBS = new ConcurrentHashMap<>();

    /**
     * 注册内置数据库实现
     *
     * @param database 数据库实现
     */
    public static void registerBuiltin(AbstractDatabase database) {
        Objects.requireNonNull(database, "database 不能为 null");
        BUILTIN_DBS.put(database.getDbType(), database);
    }

    /**
     * 注册用户自定义数据库实现
     *
     * @param database 数据库实现
     */
    public static void registerCustom(AbstractDatabase database) {
        Objects.requireNonNull(database, "database 不能为 null");
        CUSTOM_DBS.put(database.getDbType(), database);
    }

    /**
     * 按 DbType 获取数据库实现
     *
     * <p>优先返回用户自定义实现，其次返回内置实现。
     *
     * @param dbType 数据库类型
     * @return 数据库实现，未注册时返回 null
     */
    public static AbstractDatabase get(DbType dbType) {
        AbstractDatabase db = CUSTOM_DBS.get(dbType);
        if (ObjectUtil.isNotNull(db)) {
            return db;
        }
        return BUILTIN_DBS.get(dbType);
    }

    /**
     * 获取所有已注册的数据库实现（自定义 + 内置）
     *
     * @return 数据库实现列表
     */
    public static List<AbstractDatabase> getAll() {
        List<AbstractDatabase> all = new ArrayList<>(CUSTOM_DBS.values());
        for (AbstractDatabase db : BUILTIN_DBS.values()) {
            if (!CUSTOM_DBS.containsKey(db.getDbType())) {
                all.add(db);
            }
        }
        return all;
    }

    /**
     * 根据 JDBC URL 自动识别数据库类型
     *
     * <p>遍历所有已注册的 AbstractDatabase，调用 {@link AbstractDatabase#matches(String)} 匹配。
     * 自定义实现优先于内置实现。
     *
     * @param url JDBC URL
     * @return 匹配的数据库实现
     * @throws FrameworkException 无法识别数据库类型时抛出
     */
    public static AbstractDatabase detect(String url) {
        if (StrUtil.isBlank(url)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        // 优先匹配自定义实现
        for (AbstractDatabase db : CUSTOM_DBS.values()) {
            if (db.matches(url)) {
                return db;
            }
        }
        // 其次匹配内置实现
        for (AbstractDatabase db : BUILTIN_DBS.values()) {
            if (db.matches(url)) {
                return db;
            }
        }
        throw new FrameworkException(DataSourceReason.DATABASE_DIALECT_NOT_FOUND);
    }
}

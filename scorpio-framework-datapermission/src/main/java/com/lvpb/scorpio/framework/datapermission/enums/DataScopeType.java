package com.lvpb.scorpio.framework.datapermission.enums;

import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 数据范围类型。未配置用 {@code null}，不参与并集；全部角色都未配置时按本人处理。
 *
 * <p>编码：1 全部，2 本租户，3 本人，4 本部门，5 本部门及以下，6 自定义部门，7 行政区划。
 * {@code 100} 及以上交给 {@code DataScopePredicateProvider}，用 {@code scopeType()} 声明。</p>
 *
 * <p>不设“无数据”编码。接口是否可访问由功能权限决定，不由数据范围表达。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Getter
@AllArgsConstructor
public enum DataScopeType {

    /**
     * 全部数据（恒真直通——任一角色含全部即全量，并集短路）
     */
    ALL(1, "全部"),
    /**
     * 本租户。租户模块未引入时，这是管理员查看本租户全部数据的范围；
     * 租户条件已存在时再加一次等值条件，结果相同。
     */
    TENANT_ALL(2, "本租户"),
    /**
     * 本人。用户没有任何范围配置时的默认范围。
     */
    SELF(3, "本人"),
    /**
     * 本部门（ORG）
     */
    ORG(4, "本部门"),
    /**
     * 本部门及以下（ORG_AND_CHILD——子树经 OrgClosureProvider SPI，
     * 谓词对象接口默认 IN 集合，业务可返回子查询形态）
     */
    ORG_AND_CHILD(5, "本部门及以下"),
    /**
     * 自定义部门（CUSTOM_ORG——范围明细由 DataScopeUserProvider 一并返回）
     */
    CUSTOM_ORG(6, "自定义部门"),
    /**
     * 行政区划。省级放行；市级及以下按 {@code RegionProvider} 返回的区划集合做 IN 条件。
     */
    REGION(7, "行政区划");

    private final int code;
    private final String description;

    /**
     * 按编码解析内置枚举（100+ 业务码返回 null——经 SPI 解析）。
     *
     * @param code 编码（可空——NULL=未配置）
     * @return 内置枚举；null=未配置或业务自定义码
     */
    public static DataScopeType fromCode(Integer code) {
        if (Objects.isNull(code)) {
            return null;
        }
        for (DataScopeType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }

    /**
     * 业务自定义码下界（100 起——契约）
     */
    public static final int CUSTOM_CODE_BASE = 100;
}

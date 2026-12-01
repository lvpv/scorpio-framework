package com.lvpb.scorpio.framework.datapermission.enums;

import cn.hutool.core.util.ObjectUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 数据范围类型枚举（19 号规格——裁决 Q4 终稿：7 内置值 + NULL=未配置，0 废码不设）
 *
 * <p><b>编码终稿</b>（09 号 v1.1 修订）：NULL=未配置（不参与并集；全角色未配置走
 * SELF 兜底）/ 1=全部 / 2=本租户 / 3=本人 / 4=本部门 / 5=本部门及以下 /
 * 6=自定义部门 / 7=行政区划 / <b>100+=业务自定义</b>（DataScopePredicateProvider
 * SPI 注册，scopeType() 字符串声明）。</p>
 *
 * <p><b>历史裁决链</b>：Q4 用户裁决砍掉 0=无（RuoYi 传统死码——09 号建表默认 3，
 * 0 无自然产生路径；运行行为与 NULL 完全一致）；"禁止看数据"归功能权限
 * （@SaCheckPermission 拒绝接口），不由数据范围表达。</p>
 *
 * @author lvpb
 */
@Getter
@AllArgsConstructor
public enum DataScopeType {

    /**
     * 全部数据（恒真直通——任一角色含全部即全量，19 号并集短路）
     */
    ALL(1, "全部"),
    /**
     * 本租户（TENANT_ALL——19 号 Q2 裁决保留：tenant 模块缺席时是"管理员看全租户"
     * 唯一表达；tenant 在场时条件重复无害——优化器消除）
     */
    TENANT_ALL(2, "本租户"),
    /**
     * 本人（SELF——用户无任何范围时的兜底默认，09 号需求 1）
     */
    SELF(3, "本人"),
    /**
     * 本部门（ORG）
     */
    ORG(4, "本部门"),
    /**
     * 本部门及以下（ORG_AND_CHILD——子树经 OrgClosureProvider SPI，
     * 19 号 Q1 裁决：谓词对象接口默认 IN 集合，业务可返回子查询形态）
     */
    ORG_AND_CHILD(5, "本部门及以下"),
    /**
     * 自定义部门（CUSTOM_ORG——范围明细由 DataScopeUserProvider 一并返回）
     */
    CUSTOM_ORG(6, "自定义部门"),
    /**
     * 行政区划（REGION——19 号 Q6 裁决完整内置：省级放行 + 市级及以下
     * IN 集合；深度语义由 RegionProvider 自答）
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
        if (ObjectUtil.isNull(code)) {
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
     * 业务自定义码下界（100 起——09 号契约）
     */
    public static final int CUSTOM_CODE_BASE = 100;
}

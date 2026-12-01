package com.lvpb.scorpio.framework.test.datapermission;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.ExceptionCode;
import com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreSupport;
import com.lvpb.scorpio.framework.datapermission.enums.DataScopeType;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.datapermission.exception.DatapermissionReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeTableConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * datapermission 模块单元测试合集（19 号规格——枚举钉死/谓词转译/降级链/码表）。
 *
 * @author lvpb
 */
class DataPermissionUnitTests {

    /**
     * 每用例后清理跳过标记。
     */
    @AfterEach
    void clean() {
        DataScopeIgnoreSupport.clear();
    }

    /**
     * Q4 裁决钉死：7 内置值编码 + 0 废码不设 + 100 自定义界。
     */
    @Test
    void enumCodesFollowFinalizedContract() {
        assertThat(DataScopeType.ALL.getCode()).isEqualTo(1);
        assertThat(DataScopeType.TENANT_ALL.getCode()).isEqualTo(2);
        assertThat(DataScopeType.SELF.getCode()).isEqualTo(3);
        assertThat(DataScopeType.ORG.getCode()).isEqualTo(4);
        assertThat(DataScopeType.ORG_AND_CHILD.getCode()).isEqualTo(5);
        assertThat(DataScopeType.CUSTOM_ORG.getCode()).isEqualTo(6);
        assertThat(DataScopeType.REGION.getCode()).isEqualTo(7);
        assertThat(DataScopeType.CUSTOM_CODE_BASE).isEqualTo(100);
        // 未配置/未知码 → null（0 已废——Q4 裁决）
        assertThat(DataScopeType.fromCode(null)).isNull();
        assertThat(DataScopeType.fromCode(0)).isNull();
        assertThat(DataScopeType.fromCode(100)).isNull();
        assertThat(DataScopeType.fromCode(99)).isNull();
    }

    /**
     * SqlPredicate 四形态转译（04 红线：结构化非拼接）。
     */
    @Test
    void sqlPredicateTranslatesFourForms() throws Exception {
        // EQUALS
        assertThat(SqlPredicate.equals("create_by", 1001L).toExpression("t.create_by").toString())
                .isEqualTo("t.create_by = 1001");
        // IN
        assertThat(SqlPredicate.in("dept_id", Set.of(1002L, 1005L)).toExpression("t.dept_id").toString())
                .contains("t.dept_id IN").contains("1002").contains("1005");
        // IN_SUBQUERY
        assertThat(SqlPredicate.inSubquery("dept_id", "SELECT org_id FROM sys_org_closure WHERE ancestor_id = 1002")
                        .toExpression("t.dept_id").toString())
                .contains("t.dept_id IN (SELECT org_id FROM sys_org_closure");
        // RAW（经 parseCondExpression 的合法条件）
        net.sf.jsqlparser.expression.Expression raw = net.sf.jsqlparser.parser.CCJSqlParserUtil
                .parseCondExpression("t.id IN (SELECT record_id FROM flow WHERE user_id = 9)");
        assertThat(SqlPredicate.raw(raw).toExpression("t.id").toString())
                .contains("flow");
    }

    /**
     * 空集合 IN 恒假（fail-safe 兜底——无部门/无下级语义）。
     */
    @Test
    void emptyInCollectionFallsBackAlwaysFalse() {
        String sql = SqlPredicate.in("dept_id", List.of()).toExpression("t.dept_id").toString();
        assertThat(sql).isEqualTo("1 = 0");
    }

    /**
     * RAW 形态 null 恒假（⑧ SPI 签名 @Nullable 语义钉死——业务返回 null=该用户此范围无数据）。
     */
    @Test
    void rawNullPredicateFallsBackAlwaysFalse() {
        assertThat(SqlPredicate.raw(null).toExpression("t.id").toString()).isEqualTo("1 = 0");
    }

    /**
     * 等值 null 值恒假（@Nullable value 语义钉死）。
     */
    @Test
    void equalsNullValueFallsBackAlwaysFalse() {
        assertThat(SqlPredicate.equals("create_by", null).toExpression("t.create_by").toString())
                .isEqualTo("1 = 0");
    }

    /**
     * 子查询非法（防注入红线）→ fail-closed 恒假。
     */
    @Test
    void malformedSubqueryFallsClosed() {
        String sql = SqlPredicate.inSubquery("dept_id", "INVALID ''' SQL ; DROP TABLE x")
                .toExpression("t.dept_id").toString();
        assertThat(sql).isEqualTo("1 = 0");
    }

    /**
     * R15：协议走 CoreExceptionCode；SPI 缺席走 DatapermissionReason。
     */
    @Test
    void exceptionLayeringFollowsR15() {
        assertThat(CoreExceptionCode.FORBIDDEN.code()).isEqualTo(10000002003L);
        assertThat(CoreExceptionCode.UNAUTHORIZED.code()).isEqualTo(10000002001L);
        assertThat(DatapermissionReason.SPI_PROVIDER_REQUIRED.module()).isEqualTo("datapermission");
        assertThat(DatapermissionReason.SPI_PROVIDER_REQUIRED.reason()).isEqualTo("SPI_PROVIDER_REQUIRED");
    }

    /**
     * Q3-B 编程式跳过通道：标记生效 + finally 自动清理。
     */
    @Test
    void programmaticSkipChannelWorks() {
        assertThat(com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreContext.isSkip())
                .isFalse();
        com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreContext
                .executeWithoutDataScope(() ->
                        assertThat(com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreContext.isSkip())
                                .isTrue());
        assertThat(com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreContext.isSkip())
                .isFalse();
    }

    /**
     * DataScopeTableConfig record 语义（SPI 数据面）。
     */
    @Test
    void tableConfigRecord() {
        DataScopeTableConfig config = new DataScopeTableConfig(
                "biz_work_order", "create_by", "create_dept", "tenant_id", "region_code");
        assertThat(config.tableName()).isEqualTo("biz_work_order");
        assertThat(config.orgIdColumn()).isEqualTo("create_dept");
        assertThat(config.regionCodeColumn()).isEqualTo("region_code");
    }
}

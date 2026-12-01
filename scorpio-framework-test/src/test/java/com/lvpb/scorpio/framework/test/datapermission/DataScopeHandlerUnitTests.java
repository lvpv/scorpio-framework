package com.lvpb.scorpio.framework.test.datapermission;

import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.datapermission.config.ScorpioDatapermissionProperties;
import com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreContext;
import com.lvpb.scorpio.framework.datapermission.core.DataScopeHandler;
import com.lvpb.scorpio.framework.datapermission.enums.DataScopeType;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeConfigProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopePredicateProvider;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeTableConfig;
import com.lvpb.scorpio.framework.datapermission.spi.DataScopeUserProvider;
import com.lvpb.scorpio.framework.datapermission.spi.OrgClosureProvider;
import com.lvpb.scorpio.framework.datapermission.spi.RegionProvider;
import com.lvpb.scorpio.framework.datapermission.expression.SqlPredicate;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DataScopeHandler 行为级测试（19 号——并集/兜底/短路/降级/DENY/写改写谓词）。
 *
 * <p>handler 经 UserContext 取上下文——用例前置 UserInfo 写入、后置清理。</p>
 *
 * @author lvpb
 */
class DataScopeHandlerUnitTests {

    private final Table table = new Table("biz_work_order");

    /**
     * 每用例后清理用户与跳过上下文（防线程污染）。
     */
    @AfterEach
    void cleanup() {
        UserContext.set(null);
        DataScopeIgnoreSupportClear.clear();
    }

    /**
     * 清理桥（handler 的 IgnoreSupport 包内公开包装）。
     */
    private static class DataScopeIgnoreSupportClear {
        static void clear() {
            // 反射不可用——直接经 IgnoreContext 清（同包路径不可达，改用 Support 的公开清理等价物）
            com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreSupport.clear();
        }
    }

    /**
     * 固件：handler 构造（全 SPI 内联实现——范围集/表配置可控）。
     */
    private DataScopeHandler handler(List<DataScopeUserProvider.DataScope> scopes,
                                     DataScopeTableConfig config) {
        DataScopeUserProvider userProvider = userId -> scopes;
        DataScopeConfigProvider configProvider = tableName -> config;
        OrgClosureProvider orgProvider = (orgIds, column) ->
                SqlPredicate.in(column, Set.of(1002L, 1005L, 1006L));
        RegionProvider regionProvider = (code, level) -> Set.of("150100", "150102", "150103");
        return new DataScopeHandler(configProvider, userProvider, orgProvider,
                regionProvider, List.of(), new ScorpioDatapermissionProperties());
    }

    /**
     * 登录张三（userId=9 / tenantId=1 / 部门 1002 / 区划 150100 市级）。
     */
    private void login() {
        UserContext.set(UserInfo.builder().userId(9L).username("zhangsan")
                .tenantId(1L).orgIds(Set.of(1002L)).regionCode("150100").regionLevel(2).build());
    }

    /**
     * Q1 并集裁决：多范围 OR 拼接（本人 OR 本部门——非 min 取宽）。
     */
    @Test
    void unionOfSelfAndOrg() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", "create_by", "create_dept", null, null);
        DataScopeHandler h = handler(List.of(
                new DataScopeUserProvider.DataScope(DataScopeType.SELF.getCode(), null, null),
                new DataScopeUserProvider.DataScope(DataScopeType.ORG.getCode(), null, null)), config);
        Expression result = h.getSqlSegment(table, null, "com.demo.mapper.selectList");
        String sql = result.toString();
        assertThat(sql).contains("OR").contains("create_by = 9").contains("create_dept IN");
        // 外层括号包裹（OR 优先级防护）
        assertThat(sql).startsWith("(");
    }

    /**
     * ALL 短路直通（任一角色含全部即全量——19 号并集短路）。
     */
    @Test
    void allScopeShortCircuits() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", "create_by", null, null, null);
        DataScopeHandler h = handler(List.of(
                new DataScopeUserProvider.DataScope(DataScopeType.ALL.getCode(), null, null),
                new DataScopeUserProvider.DataScope(DataScopeType.SELF.getCode(), null, null)), config);
        // ALL 在前短路——getSqlSegment 返回 null（不改写，含 where 原样）
        assertThat(h.getSqlSegment(table, null, "mapper")).isNull();
    }

    /**
     * 09 号需求 1：用户无任何范围 → SELF 兜底。
     */
    @Test
    void emptyScopesFallBackToSelf() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", "create_by", null, null, null);
        DataScopeHandler h = handler(List.of(), config);
        Expression result = h.getSqlSegment(table, null, "mapper");
        assertThat(result.toString()).contains("create_by = 9");
    }

    /**
     * Q3-A 降级链：ORG 缺部门列 → 降级 SELF + 生成本人条件。
     */
    @Test
    void missingOrgColumnDegradesToSelf() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", "create_by", null, null, null);
        DataScopeHandler h = handler(List.of(
                new DataScopeUserProvider.DataScope(DataScopeType.ORG.getCode(), null, null)), config);
        Expression result = h.getSqlSegment(table, null, "mapper");
        // 降级生成 t.create_by = 9（本人条件——Q3-A 用户裁决）
        assertThat(result.toString()).contains("create_by = 9");
    }

    /**
     * Q6 REGION：市级用户 → 本级+下级区划 IN 集合。
     */
    @Test
    void regionScopeBuildsInSet() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", null, null, null, "region_code");
        DataScopeHandler h = handler(List.of(
                new DataScopeUserProvider.DataScope(DataScopeType.REGION.getCode(), null, null)), config);
        Expression result = h.getSqlSegment(table, null, "mapper");
        assertThat(result.toString())
                .contains("region_code IN").contains("150100").contains("150102").contains("150103");
    }

    /**
     * Q1 ORG_AND_CHILD：子树经 OrgClosureProvider 谓词（IN 集合形态）。
     */
    @Test
    void orgAndChildUsesClosurePredicate() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", "create_by", "create_dept", null, null);
        DataScopeHandler h = handler(List.of(
                new DataScopeUserProvider.DataScope(DataScopeType.ORG_AND_CHILD.getCode(), null, null)), config);
        Expression result = h.getSqlSegment(table, null, "mapper");
        assertThat(result.toString()).contains("create_dept IN").contains("1002").contains("1005").contains("1006");
    }

    /**
     * 写改写谓词同构（Q5：handler 对 UPDATE/DELETE 的 WHERE 生成与 SELECT 同一份谓词——
     * MP 官方三语句回调同一 getSqlSegment，本用例验证谓词可平移）。
     */
    @Test
    void writeGuardUsesSamePredicate() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", "create_by", null, null, null);
        DataScopeHandler h = handler(List.of(
                new DataScopeUserProvider.DataScope(DataScopeType.SELF.getCode(), null, null)), config);
        // SELECT 与 UPDATE 拿到的追加条件是同一份（越权 DELETE → WHERE id=? AND create_by=9 → 0 行）
        Expression selectWhere = h.getSqlSegment(table, null, "selectMapper");
        Expression updateWhere = h.getSqlSegment(table, null, "updateMapper");
        assertThat(selectWhere.toString()).isEqualTo(updateWhere.toString());
        assertThat(updateWhere.toString()).contains("create_by = 9");
    }

    /**
     * Q3-B 跳过通道：@IgnoreDataScope 标记后原 where 透传。
     */
    @Test
    void skipChannelPassesThrough() {
        login();
        var config = new DataScopeTableConfig("biz_work_order", "create_by", null, null, null);
        DataScopeHandler h = handler(List.of(
                new DataScopeUserProvider.DataScope(DataScopeType.SELF.getCode(), null, null)), config);
        net.sf.jsqlparser.expression.operators.relational.EqualsTo existingWhere =
                new net.sf.jsqlparser.expression.operators.relational.EqualsTo();
        com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreSupport.mark();
        Expression result = h.getSqlSegment(table, existingWhere, "mapper");
        // 跳过态：原 where 对象原样透传（未追加）
        assertThat(result).isSameAs(existingWhere);
    }
}

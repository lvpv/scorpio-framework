package com.lvpb.scorpio.framework.dynamic.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.dynamic.exception.DynamicReason;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class IsolationPredicatesTest {

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void applyTenantRequiresContext() {
        QuerySpec query = QuerySpec.from("t").select("id");
        assertThatThrownBy(() -> IsolationPredicates.applyTenant(query))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(DynamicReason.TENANT_REQUIRED);
    }

    @Test
    void applyTenantAndNotDeleted() {
        TenantContext.setTenantId(7L);
        QuerySpec query = QuerySpec.from("t").select("id");
        IsolationPredicates.applyTenant(query);
        IsolationPredicates.applyNotDeleted(query);
        QuerySpec.Compiled compiled = query.compile();
        assertThat(compiled.sql()).contains("\"tenant_id\" = ?").contains("\"deleted\" = ?");
        assertThat(compiled.params()).containsExactly(7L, 0);
    }

    @Test
    void ignoreSkipsTenant() {
        TenantContext.setIgnore(true);
        QuerySpec query = QuerySpec.from("t").select("id");
        IsolationPredicates.applyTenant(query);
        assertThat(query.compile().sql()).doesNotContain("tenant_id");
    }
}

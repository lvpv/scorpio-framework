package com.lvpb.scorpio.framework.dynamic.sql;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InsertSpecTest {

    @Test
    void compilesParameterizedInsert() {
        InsertSpec.Compiled compiled = InsertSpec.into("user_form")
                .set("id", 1L)
                .set("tenant_id", 2L)
                .set("title", "x")
                .compile();
        assertThat(compiled.sql()).isEqualTo(
                "INSERT INTO \"user_form\" (\"id\", \"tenant_id\", \"title\") VALUES (?, ?, ?)");
        assertThat(compiled.params()).containsExactly(1L, 2L, "x");
    }
}

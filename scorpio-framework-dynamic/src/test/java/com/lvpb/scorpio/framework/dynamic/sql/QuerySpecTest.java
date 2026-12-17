package com.lvpb.scorpio.framework.dynamic.sql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class QuerySpecTest {

    @Test
    void compilesParameterizedSelect() {
        QuerySpec.Compiled compiled = QuerySpec.from("user_form")
                .select("id", "title")
                .eq("tenant_id", 1L)
                .in("status", List.of(1, 2))
                .andRawPredicate("\"dept_id\" IN (?)", 9L)
                .orderBy("id", true)
                .limit(20)
                .offset(40)
                .compile();
        assertThat(compiled.sql()).isEqualTo(
                "SELECT \"id\", \"title\" FROM \"user_form\" WHERE \"tenant_id\" = ? AND \"status\" IN (?, ?) AND (\"dept_id\" IN (?)) ORDER BY \"id\" ASC LIMIT ? OFFSET ?");
        assertThat(compiled.params()).containsExactly(1L, 1, 2, 9L, 20, 40);
    }

    @Test
    void supportsRangePredicates() {
        QuerySpec.Compiled compiled = QuerySpec.from("t")
                .select("id")
                .gte("n", 1)
                .lte("n", 9)
                .between("d", "a", "z")
                .compile();
        assertThat(compiled.sql()).contains("\"n\" >= ?")
                .contains("\"n\" <= ?")
                .contains("\"d\" BETWEEN ? AND ?");
        assertThat(compiled.params()).containsExactly(1, 9, "a", "z");
    }

    @Test
    void curatedProjectionsAndOrLike() {
        QuerySpec.Compiled compiled = QuerySpec.from("user_form")
                .mysql()
                .selectCastAsChar("id", "id")
                .selectAs("data_json", "dataJson")
                .selectDateFormat("create_time", "createTime")
                .orLikeAny(List.of("title", "remark"), "%x%")
                .orderBy("id", false)
                .limit(10)
                .offset(0)
                .compile();
        assertThat(compiled.sql()).isEqualTo(
                "SELECT CAST(`id` AS CHAR) AS `id`, `data_json` AS `dataJson`, "
                        + "DATE_FORMAT(`create_time`, '%Y-%m-%d %H:%i:%s') AS `createTime` "
                        + "FROM `user_form` WHERE (`title` LIKE ? OR `remark` LIKE ?) "
                        + "ORDER BY `id` DESC LIMIT ? OFFSET ?");
        assertThat(compiled.params()).containsExactly("%x%", "%x%", 10, 0);
    }

    @Test
    void selectCount() {
        QuerySpec.Compiled compiled = QuerySpec.from("t").mysql().selectCount().like("data_json", "%a%").compile();
        assertThat(compiled.sql()).isEqualTo("SELECT COUNT(1) FROM `t` WHERE `data_json` LIKE ?");
        assertThat(compiled.params()).containsExactly("%a%");
    }
}


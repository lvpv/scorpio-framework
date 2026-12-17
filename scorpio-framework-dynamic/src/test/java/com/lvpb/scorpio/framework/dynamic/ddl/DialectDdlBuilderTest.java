package com.lvpb.scorpio.framework.dynamic.ddl;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class DialectDdlBuilderTest {

    @Test
    void createTableAnsi() {
        String ddl = DialectDdlBuilder.ansi().createTable("user_form", List.of(
                ColumnDef.of("id", ColumnType.BIGINT).asPrimaryKey(),
                ColumnDef.of("tenant_id", ColumnType.BIGINT).notNull(),
                ColumnDef.of("title", ColumnType.VARCHAR).length(128).notNull(),
                ColumnDef.of("deleted", ColumnType.INT).notNull()));
        assertThat(ddl).isEqualTo(
                "CREATE TABLE \"user_form\" (\"id\" BIGINT NOT NULL, \"tenant_id\" BIGINT NOT NULL, "
                        + "\"title\" VARCHAR(128) NOT NULL, \"deleted\" INT NOT NULL, "
                        + "PRIMARY KEY (\"id\"))");
    }

    @Test
    void addColumnMysql() {
        String ddl = DialectDdlBuilder.mysql().addColumn(
                "user_form", ColumnDef.of("remark", ColumnType.TEXT));
        assertThat(ddl).isEqualTo("ALTER TABLE `user_form` ADD COLUMN `remark` LONGTEXT");
    }
}

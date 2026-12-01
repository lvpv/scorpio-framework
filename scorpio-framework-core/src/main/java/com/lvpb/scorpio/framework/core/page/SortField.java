package com.lvpb.scorpio.framework.core.page;

import com.lvpb.scorpio.framework.core.enums.SortDirection;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 排序字段。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SortField {

    private String field;
    private SortDirection direction;

    public SortField(String field) {
        this.field = field;
        this.direction = SortDirection.ASC;
    }

    public static SortField of(String field, SortDirection direction) {
        return new SortField(field, direction);
    }

    public static SortField asc(String field) {
        return new SortField(field, SortDirection.ASC);
    }

    public static SortField desc(String field) {
        return new SortField(field, SortDirection.DESC);
    }
}

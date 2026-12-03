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

    /** 排序列名（须经白名单校验后再用） */
    private String field;

    /** 排序方向；缺省构造为升序时见单参构造 */
    private SortDirection direction;

    /**
     * 按字段升序。
     *
     * @param field 列名
     */
    public SortField(String field) {
        this.field = field;
        this.direction = SortDirection.ASC;
    }

    /**
     * 工厂：字段 + 方向。
     *
     * @param field     列名
     * @param direction 方向
     * @return 排序项
     */
    public static SortField of(String field, SortDirection direction) {
        return new SortField(field, direction);
    }

    /**
     * 升序。
     *
     * @param field 列名
     * @return 排序项
     */
    public static SortField asc(String field) {
        return new SortField(field, SortDirection.ASC);
    }

    /**
     * 降序。
     *
     * @param field 列名
     * @return 排序项
     */
    public static SortField desc(String field) {
        return new SortField(field, SortDirection.DESC);
    }
}

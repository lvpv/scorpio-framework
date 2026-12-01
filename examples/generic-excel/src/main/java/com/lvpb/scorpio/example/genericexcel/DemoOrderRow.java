package com.lvpb.scorpio.example.genericexcel;

import com.lvpb.scorpio.framework.excel.annotation.ExcelColumn;
import com.lvpb.scorpio.framework.excel.annotation.ExcelExport;

/**
 * 演示导出行（注解式 VO）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@ExcelExport(sheetName = "orders", fileName = "orders")
public class DemoOrderRow {

    @ExcelColumn(value = "订单号", order = 1)
    private String orderNo;

    @ExcelColumn(value = "金额", order = 2)
    private long amount;

    /**
     * @param orderNo 订单号
     * @param amount  金额
     */
    public DemoOrderRow(String orderNo, long amount) {
        this.orderNo = orderNo;
        this.amount = amount;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public long getAmount() {
        return amount;
    }
}

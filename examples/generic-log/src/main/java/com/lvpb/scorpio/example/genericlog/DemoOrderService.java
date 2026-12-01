package com.lvpb.scorpio.example.genericlog;

import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.annotation.OperationLog;
import com.lvpb.scorpio.framework.log.annotation.OperationType;
import org.springframework.stereotype.Service;

/**
 * 带 @OperationLog 的演示服务（SYNC 投递）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Service
public class DemoOrderService {

    /**
     * 创建订单（记元数据，零 payload）。
     *
     * @param orderNo 订单号
     * @return 回显
     */
    @OperationLog(module = "order", type = OperationType.CREATE, desc = "创建订单",
            delivery = LogDeliveryMode.SYNC)
    public String create(String orderNo) {
        return "created:" + orderNo;
    }
}

package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.annotation.OperationLog;
import com.lvpb.scorpio.framework.log.annotation.OperationType;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 log 探针：@OperationLog + 内存 LogStore（三表归 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/log")
public class PlatformLogController {

    private final PlatformFormAuditService auditService;
    private final SliceLogStore store;

    /**
     * @param auditService 带注解的审计服务
     * @param store        切片内存 Store
     */
    public PlatformLogController(PlatformFormAuditService auditService, SliceLogStore store) {
        this.auditService = auditService;
        this.store = store;
    }

    /**
     * 触发一次表单提交审计并读回 Store。
     *
     * @param formId 表单 ID
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "FORM-LOG-1") String formId) {
        store.clear();
        auditService.submit(formId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("formId", formId);
        body.put("operationCount", store.operations().size());
        body.put("moduleCode", store.operations().isEmpty()
                ? null : store.operations().getFirst().moduleCode());
        body.put("operationType", store.operations().isEmpty()
                ? null : store.operations().getFirst().operationType());
        body.put("ok", !store.operations().isEmpty()
                && "platform-form".equals(store.operations().getFirst().moduleCode()));
        return ActionResult.success(body);
    }

    /**
     * 平台表单提交审计服务。
     */
    @Service
    public static class PlatformFormAuditService {

        /**
         * @param formId 表单 ID
         * @return 回显
         */
        @OperationLog(module = "platform-form", type = OperationType.UPDATE, desc = "提交表单",
                delivery = LogDeliveryMode.SYNC)
        public String submit(String formId) {
            return "submitted:" + formId;
        }
    }

    /**
     * 切片内存 LogStore。
     */
    @Component
    public static class SliceLogStore implements LogStore {

        private final List<OperationLogEntry> operations = new CopyOnWriteArrayList<>();

        @Override
        public void saveOperation(OperationLogEntry entry) {
            operations.add(entry);
        }

        @Override
        public void saveBatch(List<OperationLogEntry> entries) {
            operations.addAll(entries);
        }

        @Override
        public void saveLogin(LoginLogEntry entry) {
            // 探针不验证登录表
        }

        @Override
        public void saveSecurity(SecurityLogEntry entry) {
            // 探针不验证安全表
        }

        /**
         * @return 操作日志快照
         */
        public List<OperationLogEntry> operations() {
            return Collections.unmodifiableList(new ArrayList<>(operations));
        }

        /** 清空 */
        public void clear() {
            operations.clear();
        }
    }
}

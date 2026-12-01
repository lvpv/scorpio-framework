package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.EventBus;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 mq 探针：LOCAL EventBus 投递（Outbox/账本仍在 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/mq")
public class PlatformMqController {

    private final EventBus eventBus;
    private final SliceFormSubmittedSink sink;

    /**
     * @param eventBus 事件总线
     * @param sink     切片监听槽
     */
    public PlatformMqController(EventBus eventBus, SliceFormSubmittedSink sink) {
        this.eventBus = eventBus;
        this.sink = sink;
    }

    /**
     * 发布表单提交事件并读回监听结果。
     *
     * @param formId 表单 ID
     * @return 探针数据
     */
    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe(
            @RequestParam(defaultValue = "FORM-1") String formId) {
        eventBus.publish(new SliceFormSubmittedEvent(formId));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("formId", formId);
        body.put("delivered", formId.equals(sink.lastFormId()));
        body.put("lastFormId", sink.lastFormId());
        return ActionResult.success(body);
    }

    /**
     * 切片表单提交事件。
     */
    @DomainEventType("slice.form.submitted")
    public static class SliceFormSubmittedEvent extends DomainEvent {

        private final String formId;

        /**
         * @param formId 表单 ID
         */
        public SliceFormSubmittedEvent(String formId) {
            this.formId = formId;
            setAggregateType("Form");
        }

        /**
         * @return 表单 ID
         */
        public String getFormId() {
            return formId;
        }
    }

    /**
     * 切片 LOCAL 接收槽。
     */
    @Component
    public static class SliceFormSubmittedSink {

        private final AtomicReference<String> lastFormId = new AtomicReference<>();

        /**
         * @param event 表单提交事件
         */
        @EventListener
        public void onSubmitted(SliceFormSubmittedEvent event) {
            lastFormId.set(event.getFormId());
        }

        /**
         * @return 最近表单 ID
         */
        public String lastFormId() {
            return lastFormId.get();
        }
    }
}

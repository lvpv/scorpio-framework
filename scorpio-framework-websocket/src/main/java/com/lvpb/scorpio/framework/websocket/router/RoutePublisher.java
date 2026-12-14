package com.lvpb.scorpio.framework.websocket.router;

/**
 * 跨节点发布端口。生产实现写 Redisson 主题；测试可替换为会失败的实现。
 *
 * @author lvpb
 */
@FunctionalInterface
public interface RoutePublisher {

    /**
     * 发布一条 JSON 信封。失败抛出异常，调用方不再对本节点重复投递。
     *
     * @param json 信封
     */
    void publish(String json);
}

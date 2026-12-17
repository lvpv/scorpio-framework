package com.lvpb.scorpio.framework.websocket.router;

/**
 * 跨节点消息总线。广播给全集群；节点主题只投指定节点。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public interface ClusterMessageBus {

    /**
     * 发布到广播主题（频道扇出、踢线）。
     *
     * @param json 信封
     */
    void publishBroadcast(String json);

    /**
     * 发布到节点定向主题。
     *
     * @param nodeId 目标节点
     * @param json   信封
     */
    void publishToNode(String nodeId, String json);

    /**
     * 摘掉订阅。
     */
    void close();
}

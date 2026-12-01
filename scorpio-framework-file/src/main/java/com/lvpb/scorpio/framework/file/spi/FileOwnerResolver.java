package com.lvpb.scorpio.framework.file.spi;

import com.lvpb.scorpio.framework.file.store.FileMetadata;

/**
 * 文件归属解析 SPI（31 号 Q4-Ext——上传时业务告诉框架"空间算谁的"）。
 *
 * <p>不注册时缺省 USER+上传者（个人空间最保守归责）。工单模块实现示例：
 * resolve → 查工单所属部门——"空间算部门"由业务定。</p>
 *
 * @author lvpb
 */
public interface FileOwnerResolver {

    /**
     * 本解析器服务的业务类型（与 FileAccessPolicy 同键路由）。
     *
     * @return businessType
     */
    String businessType();

    /**
     * 解析归属。
     *
     * @param context 当前请求侧
     * @return 归属（type+id）
     */
    FileOwner resolve(FileAccessContext context);

    /**
     * 归属载体。
     *
     * @param ownerType USER/DEPT/ORG/IM_GROUP/...
     * @param ownerId   归属 ID
     */
    record FileOwner(String ownerType, Long ownerId) {
    }
}

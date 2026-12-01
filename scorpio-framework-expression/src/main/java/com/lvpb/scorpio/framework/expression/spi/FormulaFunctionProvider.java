package com.lvpb.scorpio.framework.expression.spi;

import java.util.List;

/**
 * 纯函数提供者 SPI（35 号 Q5——编译期注册，无 IO）。
 *
 * <p><b>契约条款</b>（SPI javadoc 明示——业务实现义务）：</p>
 * <ol>
 *   <li><b>纯函数</b>——禁止网络/文件/数据库访问（需要数据走
 *       LookupDataProvider/AggregateDataProvider 通道）；</li>
 *   <li><b>注册只在启动期</b>（Bean 装配）——运行期禁注册（引擎单实例
 *       不可变纪律——防运行期注入新函数）；</li>
 *   <li><b>函数 code 全局唯一</b>（namespace:functionCode 形态防撞——
 *       与内置函数/其他 Provider 撞车启动期 fail-fast）；</li>
 *   <li>超时由框架统一施加（invoke 不感知超时——框架在引擎层
 *       Future 控制，业务函数死循环框架能杀）。</li>
 * </ol>
 *
 * @author lvpb
 */
public interface FormulaFunctionProvider {

    /**
     * 命名空间（函数前缀——业务自定义如 "hr"/"finance"）。
     *
     * @return namespace
     */
    String namespace();

    /**
     * 函数定义集（签名文档化——注册表与前端编辑器的函数目录来源）。
     *
     * @return 定义清单
     */
    List<FunctionDefinition> definitions();

    /**
     * 调用（框架按注册表路由到此——零反射直调）。
     *
     * @param functionCode 函数编码（namespace 内短名）
     * @param args         参数
     * @return 结果
     */
    Object invoke(String functionCode, List<Object> args);

    /**
     * 函数定义（签名文档化模型）。
     *
     * @param code        函数编码（namespace 内短名）
     * @param description 说明
     * @param example     示例（前端编辑器提示）
     * @param argTypes    参数类型描述（文档化——不参与强校验）
     * @param returnType  返回类型描述
     */
    record FunctionDefinition(
            String code,
            String description,
            String example,
            List<String> argTypes,
            String returnType) {
    }
}

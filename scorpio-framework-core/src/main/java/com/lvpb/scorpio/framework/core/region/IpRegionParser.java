package com.lvpb.scorpio.framework.core.region;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.CoreReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.lionsoul.ip2region.xdb.LongByteArray;
import org.lionsoul.ip2region.xdb.Searcher;
import org.lionsoul.ip2region.xdb.Version;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * IP 归属地解析器（Q-F1-20：core 终裁上收——IoT/AI/告警定位后续跨域使用）
 *
 * <p>基于 ip2region xdb 库（org.lionsoul:ip2region 3.3.7）。</p>
 *
 * <p><b>约定大于配置（2026-10-25 用户裁决）：零配置项、零 Spring Bean。</b>
 * 库文件按优先级探测约定位置，使用者将文件放对应路径即可：</p>
 * <ol>
 *   <li>代码显式初始化：{@link #init(String)} / {@link #initFromClasspath(String)}
 *       ——供能力模块（如 log）把配置接到自身属性时调用，最高优先</li>
 *   <li><b>classpath: {@value #CLASSPATH_LOCATION}</b>（★推荐默认约定）——
 *       业务项目把 xdb 文件放 {@code src/main/resources/ip2region/} 即零配置可用</li>
 *   <li>工作目录 {@value #WORKDIR_LOCATION}——外置更新场景（换库不重新打包）</li>
 * </ol>
 *
 * <p>全部未命中且被使用时抛清晰异常（含放置指引）。懒加载：首次 parse 才探测与加载，
 * 不使用 IP 解析的项目零开销、无任何文件要求。</p>
 *
 * <p>实例构造 API（{@link #IpRegionParser(String)} / {@link #fromFile(String)} /
 * {@link #fromClasspath(String)}）保留，供完全自定义路径场景。</p>
 *
 * <p>TODO(v6)：当前固定 IPv4 库（Version.IPv4），IPv6 库支持待扩展。</p>
 *
 * @author lvpb
 */
@Getter
public class IpRegionParser {

    /**
     * classpath 约定位置（推荐默认：业务项目放 src/main/resources/ip2region/ip2region.xdb）
     */
    public static final String CLASSPATH_LOCATION = "ip2region/ip2region.xdb";

    /**
     * 工作目录约定位置（外置更新场景：换库不重新打包）
     */
    public static final String WORKDIR_LOCATION = "ip2region/ip2region.xdb";

    /**
     * 库定位模式
     */
    private enum Mode {

        /**
         * 约定探测（classpath → 工作目录 → 清晰报错）
         */
        CONVENTION,

        /**
         * 显式路径（自动：文件系统优先，其次 classpath 资源）
         */
        EXPLICIT,

        /**
         * 强制文件系统
         */
        FILE,

        /**
         * 强制 classpath
         */
        CLASSPATH
    }

    /** 约定探测模式全局单例（init / getInstance 共用） */
    private static volatile IpRegionParser INSTANCE;

    /**
     * 库路径（文件路径或 classpath 资源路径；约定探测模式下为探测命中值）
     */
    private final String dbPath;

    /**
     * 探测/加载命中后的实际路径（懒加载解析时赋值；排障自知用）
     */
    private volatile String dbPathResolved;

    /**
     * 定位模式（私有枚举类型，禁止经 getter 暴露）
     */
    @Getter(AccessLevel.NONE)
    private final Mode mode;

    /**
     * 懒加载的 Searcher（volatile 双检锁）：可变内部实现，禁止经 getter 暴露
     */
    @Getter(AccessLevel.NONE)
    private volatile Searcher searcher;

    /**
     * 约定探测模式构造（懒加载：首次 parse 才探测约定位置）。
     *
     * <p>探测优先级：代码 init > classpath {@value #CLASSPATH_LOCATION} >
     * 工作目录 {@value #WORKDIR_LOCATION}，全部未命中抛清晰指引。</p>
     */
    public IpRegionParser() {
        this(null, Mode.CONVENTION);
    }

    /**
     * 显式路径构造（自动模式：文件系统优先，其次 classpath 资源）。
     *
     * @param dbPath 文件路径或 classpath 资源路径（如 ip2region/ip2region.xdb）
     */
    public IpRegionParser(@NonNull String dbPath) {
        this(dbPath, Mode.EXPLICIT);
    }

    private IpRegionParser(String dbPath, Mode mode) {
        if (mode != Mode.CONVENTION && StrUtil.isBlank(dbPath)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "ip2region 库路径不能为空", null);
        }
        this.dbPath = dbPath;
        this.mode = mode;
    }

    /**
     * 强制文件模式工厂。
     *
     * @param path xdb 文件路径
     * @return 解析器
     */
    public static IpRegionParser fromFile(@NonNull String path) {
        return new IpRegionParser(path, Mode.FILE);
    }

    /**
     * 强制 classpath 模式工厂。
     *
     * @param resourcePath classpath 资源路径
     * @return 解析器
     */
    public static IpRegionParser fromClasspath(@NonNull String resourcePath) {
        return new IpRegionParser(resourcePath, Mode.CLASSPATH);
    }

    /**
     * 代码显式初始化（最高优先级）：后续能力模块（如 log）把配置接到自身属性时调用。
     *
     * <p>单例缓存：重复调用以首次生效者为准（重复初始化抛错）。</p>
     *
     * @param dbPath 文件路径或 classpath 资源路径
     * @return 约定模式解析器（探测时命中本设置）
     */
    public static synchronized IpRegionParser init(@NonNull String dbPath) {
        if (ObjectUtil.isNotNull(INSTANCE)) {
            throw new IllegalStateException("IpRegionParser 已初始化: " + INSTANCE.dbPath
                    + "，禁止重复 init（唯一初始化纪律）");
        }
        IpRegionParser parser = new IpRegionParser(dbPath, Mode.EXPLICIT);
        INSTANCE = parser;
        return parser;
    }

    /**
     * 代码显式初始化（强制 classpath 模式）。
     *
     * @param resourcePath classpath 资源路径
     * @return 约定模式解析器
     */
    public static IpRegionParser initFromClasspath(@NonNull String resourcePath) {
        if (ObjectUtil.isNotNull(INSTANCE)) {
            throw new IllegalStateException("IpRegionParser 已初始化: " + INSTANCE.dbPath
                    + "，禁止重复 init（唯一初始化纪律）");
        }
        IpRegionParser parser = new IpRegionParser(resourcePath, Mode.CLASSPATH);
        INSTANCE = parser;
        return parser;
    }

    /**
     * 默认单例（约定探测模式）：未显式 init 时首次调用创建，后续复用。
     *
     * @return 约定探测解析器单例
     */
    public static synchronized IpRegionParser getInstance() {
        if (ObjectUtil.isNull(INSTANCE)) {
            INSTANCE = new IpRegionParser();
        }
        return INSTANCE;
    }

    /**
     * 静态便捷入口：默认单例解析。
     *
     * @param ip IP 地址
     * @return 归属地信息
     */
    public static IpRegionInfo of(@NonNull String ip) {
        return getInstance().parse(ip);
    }

    /**
     * 解析 IP 归属地（懒加载库文件）。
     *
     * @param ip IP 地址
     * @return 归属地信息
     * @throws FrameworkException 库文件缺失或查询失败
     * @throws BusinessException  IP 为空
     */
    public IpRegionInfo parse(@NonNull String ip) {
        return IpRegionInfo.fromRaw(searchRaw(ip));
    }

    /**
     * 解析并输出“国家|区域|省份|城市|ISP”合并格式。
     *
     * @param ip IP 地址
     * @return 合并格式字符串
     */
    public String format(@NonNull String ip) {
        return searchRaw(ip);
    }

    /**
     * 库路径（装配自知/排障用；约定模式在探测命中前返回约定描述）。
     *
     * @return 库路径
     */
    public String getDbPath() {
        return ObjectUtil.defaultIfNull(dbPath, "约定探测(" + CLASSPATH_LOCATION + " | " + WORKDIR_LOCATION + ")");
    }

    /**
     * 原始查询：懒加载 Searcher 后调 search。
     */
    private String searchRaw(String ip) {
        if (StrUtil.isBlank(ip)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "IP 不能为空", null);
        }
        Searcher current = obtainSearcher();
        try {
            // ip2region 未承诺 searcher 并发安全，synchronized 保守串行化（查询为内存/单文件读，开销可忽略）
            synchronized (current) {
                String region = current.search(ip);
                return Optional.ofNullable(region).orElse("0|0|0|0|0");
            }
        } catch (Exception ex) {
            throw new FrameworkException(CoreReason.IP_REGION_QUERY_FAILED,
                    "IP 归属地查询失败: ip=" + ip + ", 原因: " + ex.getMessage(), ex);
        }
    }

    /**
     * 懒加载 Searcher（双检锁）：文件 → classpath → 清晰报错。
     */
    private Searcher obtainSearcher() {
        Searcher current = searcher;
        if (ObjectUtil.isNotNull(current)) {
            return current;
        }
        synchronized (this) {
            if (ObjectUtil.isNull(searcher)) {
                searcher = createSearcher();
            }
            return searcher;
        }
    }

    private Searcher createSearcher() {
        // 约定探测模式：代码 init 命中的 INSTANCE 优先，其次 classpath 约定，最后工作目录约定
        if (mode == Mode.CONVENTION) {
            Searcher searcher = tryLoad(CLASSPATH_LOCATION, true);
            if (ObjectUtil.isNotNull(searcher)) {
                dbPathResolved = CLASSPATH_LOCATION;
                return searcher;
            }
            searcher = tryLoad(WORKDIR_LOCATION, false);
            if (ObjectUtil.isNotNull(searcher)) {
                dbPathResolved = WORKDIR_LOCATION;
                return searcher;
            }
            throw missingLibraryException();
        }
        // 显式路径模式
        Searcher searcher = tryLoad(dbPath, mode != Mode.CLASSPATH);
        if (ObjectUtil.isNotNull(searcher)) {
            dbPathResolved = dbPath;
            return searcher;
        }
        throw new FrameworkException(CoreReason.IP_REGION_LIBRARY_MISSING,
                "未找到 ip2region 库文件: " + dbPath
                        + "（文件路径或 classpath 资源路径均未命中）");
    }

    /**
     * 尝试从文件系统/classpath 加载，未命中返回 null（不抛错——探测语义）。
     */
    private Searcher tryLoad(String path, boolean tryFileFirst) {
        try {
            if (tryFileFirst && isFile(path)) {
                return Searcher.newWithFileOnly(Version.IPv4, path);
            }
            try (InputStream in = IpRegionParser.class.getClassLoader().getResourceAsStream(path)) {
                if (ObjectUtil.isNotNull(in)) {
                    LongByteArray content = Searcher.loadContentFromInputStream(in);
                    return Searcher.newWithBuffer(Version.IPv4, content);
                }
            }
        } catch (IOException ex) {
            throw new FrameworkException(CoreReason.IP_REGION_LOAD_FAILED,
                    "ip2region 库加载失败: " + path + ", 原因: " + ex.getMessage(), ex);
        }
        return null;
    }

    /**
     * 约定位置全部未命中的清晰指引异常（文案含放置路径，便于排障）。
     */
    private FrameworkException missingLibraryException() {
        return new FrameworkException(CoreReason.IP_REGION_LIBRARY_MISSING,
                "IP 归属地库未找到——请按约定放置 xdb 文件（三选一）：\n"
                        + "  1.（推荐）classpath: " + CLASSPATH_LOCATION
                        + "（即 src/main/resources/ip2region/ip2region.xdb）\n"
                        + "  2. 工作目录: " + WORKDIR_LOCATION + "\n"
                        + "  3. 代码显式初始化: IpRegionParser.init(path)\n"
                        + "不使用 IP 归属地解析的项目无需任何配置。");
    }

    private boolean isFile(String path) {
        return new File(path).isFile();
    }

}

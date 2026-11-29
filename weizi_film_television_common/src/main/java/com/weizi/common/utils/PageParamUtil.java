package com.weizi.common.utils;

/**
 * 分页参数归一工具。
 *
 * <p><b>背景（真实缺陷）：</b>项目中多处直接写 {@code (pageNum - 1) * pageSize} 计算 SQL 偏移量。
 * 一旦调用方传入 pageNum = 0（或 null），就会算出<b>负数偏移量</b>，最终拼出
 * {@code LIMIT -30, 30} 这类非法 SQL，MySQL 直接报错，接口返回 500「系统繁忙」——
 * 既不友好，也掩盖了真正原因（明明只是参数不合法）。
 *
 * <p>本工具统一收口分页参数的归一化：
 * <ul>
 *   <li>pageNum：null 或 &lt; 1 一律当作第 1 页；</li>
 *   <li>pageSize：null 或 &lt; 1 给默认值；超过上限则截断，避免一次拉取全表把内存打满；</li>
 *   <li>offset：由上面的归一化结果计算，<b>恒 &gt;= 0</b>，从根上杜绝负数 LIMIT。</li>
 * </ul>
 *
 * <p>所有分页查询都应通过 {@link #offset(Long, Long)} 取偏移量，
 * 禁止再手写 {@code (pageNum - 1) * pageSize}。
 */
public final class PageParamUtil {

    /** 默认页码（从 1 开始） */
    public static final long DEFAULT_PAGE_NUM = 1L;

    /** 默认每页条数 */
    public static final long DEFAULT_PAGE_SIZE = 10L;

    /** 每页条数上限，防止被恶意传超大值拖垮数据库与内存 */
    public static final long MAX_PAGE_SIZE = 200L;

    private PageParamUtil() {
    }

    /** 归一页码：null 或小于 1 都视为第一页 */
    public static long normalizePageNum(Long pageNum) {
        return (pageNum == null || pageNum < 1L) ? DEFAULT_PAGE_NUM : pageNum;
    }

    /** 归一每页条数：非法值给默认值，超过上限则截断 */
    public static long normalizePageSize(Long pageSize) {
        if (pageSize == null || pageSize < 1L) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    /**
     * 计算 SQL 偏移量，结果恒 &gt;= 0。
     *
     * @param pageNum  页码（从 1 开始）
     * @param pageSize 每页条数
     * @return 偏移量 offset
     */
    public static long offset(Long pageNum, Long pageSize) {
        return (normalizePageNum(pageNum) - 1L) * normalizePageSize(pageSize);
    }
}

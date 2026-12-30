package com.reporadar.modules.issuecase.enums;

/**
 * Issue 与 PR 的关联方式（发现路径）。
 * <p>
 * 顺序即强弱：KEYWORD > REFERENCE > TIME_MODULE > MANUAL。
 * 记录"怎么发现的"而不是只记结论，是因为三种方式的可信度差很多——
 * PR 正文写 "fixes #123" 是作者明说的因果关系；
 * "时间挨着 + 改了同一个目录"只是统计上的巧合，随时可能是误配。
 */
public enum LinkType {

    /** PR 标题/正文里出现修复动词 + Issue 编号（fixes #12 / closes #12 / 修复 #12） */
    KEYWORD,
    /** PR 正文只是提到了 Issue 编号（related to #12 / see #12） */
    REFERENCE,
    /** 没有编号关联，但 PR 合并时间在 Issue 创建后 14 天内，且两者提到同一批代码路径 */
    TIME_MODULE,
    /** 人工指定（M8 后台加），M5 不产生 */
    MANUAL
}
package com.reporadar.modules.issuecase.enums;

/**
 * 问题类型（按关键词归类，纯规则）。
 * <p>
 * 为什么不用模型分类：M5 阶段还没接模型，而且分类是可解释的硬规则——
 * 标题里写着 "ImportError" 就是依赖问题，不需要"智能"。
 * 分不准的落到 OTHER，不要为了覆盖率硬塞进某一类（那会让统计失真）。
 */
public enum ProblemType {

    DEPENDENCY("依赖问题"),
    BUILD("构建/编译问题"),
    RUNTIME_ERROR("运行时异常"),
    CONFIG("配置问题"),
    PERFORMANCE("性能问题"),
    DATA("数据问题"),
    API("接口问题"),
    OTHER("其他");

    private final String label;

    ProblemType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
package com.reporadar.modules.clean.rule;

/**
 * 清洗规则（策略模式）。
 * <p>
 * 为什么拆成"接口 + 多个实现"，而不是写一个几百行的 if-else：
 * 1）每条规则独立成类，单测能精确到一条，改一条不会碰坏另一条；
 * 2）新增规则只要多写一个 @Component 实现类，CleanServiceImpl 的构造参数是
 *    List&lt;CleanRule&gt;，Spring 会把所有实现自动注入进来，调用方一行都不用改（开闭原则）；
 * 3）order() 单独控制执行顺序，调整顺序只改数字，不用挪代码块。
 */
public interface CleanRule {

    /**
     * 执行顺序，数字小的先跑。
     * <p>
     * 顺序本身带业务含义：先判"这个仓库根本不该存在"（归档、机器人、重复），
     * 再判"存在但质量不够"（停更、空壳、无许可证、营销）。
     * 一个仓库可能同时命中多条，我们只报第一条命中的原因，所以要把
     * "最根本的原因"排在前面——否则日志里全是表层原因，看不出真问题。
     */
    int order();

    /** 规则判定：pass() 放行，reject() 拒绝并给出原因和明细 */
    CleanVerdict check(CleanContext ctx);
}
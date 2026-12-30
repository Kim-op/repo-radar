package com.reporadar.modules.score.enums;

/**
 * 评分维度。
 * <p>
 * 四个维度各自独立打 0~100 分（风险是扣分值），最后由 ScoreServiceImpl 按权重合成总分。
 * 为什么拆成四个维度而不是算一个大分：出了问题要知道是哪一项出了问题——
 * "这仓库总分 40" 没有任何信息量，"热度 90 但健康 20，因为停更 120 天" 才能直接支持决策。
 */
public enum ScoreDimension {

    /** 是不是真的在涨：7 日 star 增量 + fork/star 比例 */
    HEAT("热度分", "是不是真的在涨"),

    /** 能不能持续维护：最近推送、Issue 堆积、仓库年龄 */
    HEALTH("健康分", "能不能持续维护"),

    /** 值不值得花时间读：描述完整度、代码规模、语言可读性 */
    LEARNING("学习分", "值不值得花时间读"),

    /** 需要冷静看待的点：无 License、停更、fork 农场、刷星嫌疑，只扣分不给分 */
    RISK("风险扣分", "需要冷静看待的点");

    /** 中文名，日志、接口、前端都用它，改文案只改这里 */
    private final String label;

    /** 这个维度到底在回答什么问题，写进文档和日志，避免以后自己都说不清为什么有这一项 */
    private final String question;

    ScoreDimension(String label, String question) {
        this.label = label;
        this.question = question;
    }

    public String getLabel() {
        return label;
    }

    public String getQuestion() {
        return question;
    }
}
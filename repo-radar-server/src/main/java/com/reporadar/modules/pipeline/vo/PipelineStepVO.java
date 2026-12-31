package com.reporadar.modules.pipeline.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 整链里的一步。
 * <p>
 * 之所以要一步一步记，而不是只给一个"成功/失败"：整链要跑好几分钟，
 * 中间任何一个模块（尤其 M5 吃配额、M4 吃 token）挂掉，都必须能一眼看出断在哪一步、
 * 前面几步产出的东西还在不在（答案是都在，每步自己落库）。
 */
@Data
@Schema(description = "整链中的一步")
public class PipelineStepVO {

    @Schema(description = "模块号，如 M1/M2/M3/M5/M4/M8", example = "M4")
    private String stage;

    @Schema(description = "这一步在做什么", example = "项目卡生成")
    private String name;

    @Schema(description = "SUCCESS / FAILED / SKIPPED")
    private String status;

    @Schema(description = "一句话结果，结构化数字直接写在这里，前端不用再请求各模块接口", example = "项目行 10 / 通过 9 / 驳回 1")
    private String detail;

    @Schema(description = "这一步耗时（毫秒）")
    private long costMs;
}

package com.reporadar.modules.feedback.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 反馈入参（M7）。
 */
@Data
@Schema(description = "反馈入参")
public class FeedbackRequestVO {

    @Schema(description = "仓库 ID", example = "7")
    private Long repoId;

    @Schema(description = "当时看到的那张卡，可以为空", example = "3")
    private Long articleId;

    @Schema(description = "READ / FAVORITE / READ_LATER / NOT_INTERESTED", example = "FAVORITE")
    private String feedbackType;
}
package com.reporadar.modules.feedback.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 某个仓库当前的反馈状态（M7）。
 * <p>
 * 前端拿它渲染按钮的选中态：types 里有什么，"读过 / 收藏 / 稍后读 / 不感兴趣"哪个就高亮。
 */
@Data
@Schema(description = "仓库反馈状态")
public class FeedbackStateVO {

    @Schema(description = "仓库 ID")
    private Long repoId;

    @Schema(description = "已反馈的类型列表", example = "[\"FAVORITE\",\"READ_LATER\"]")
    private List<String> types;

    @Schema(description = "types 里的 READ 是不是系统自动记的（前端给这枚按钮挂「自动」小字）")
    private Boolean readAuto;
}
package com.reporadar.modules.shelf.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.shelf.service.ShelfService;
import com.reporadar.modules.shelf.vo.ShelfListVO;
import com.reporadar.modules.shelf.vo.ShelfPinRequestVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 我的书架接口。
 * <p>
 * 挂在 /api/shelf：数据源是 M7 的反馈行，但它是"读者自己的视图"，不是"反馈写入"，
 * 所以不复用 /api/feedback 前缀——以后要加登录时，这里和 admin 一样单独拦。
 */
@Tag(name = "11-我的书架", description = "按收藏/稍后读/读过/不感兴趣分栏，支持置顶与取消标记")
@RestController
@RequestMapping("/api/shelf")
@RequiredArgsConstructor
public class ShelfController {

    private final ShelfService shelfService;

    @Operation(summary = "书架整页",
            description = "enabled=false 表示书架功能被配置关掉了（radar.shelf.enabled），前端据此隐藏入口")
    @GetMapping
    public Result<ShelfListVO> list() {
        return Result.ok(shelfService.list());
    }

    @Operation(summary = "置顶 / 取消置顶", description = "显式传目标状态，幂等；返回最终是否置顶")
    @PostMapping("/pin")
    public Result<Boolean> pin(@RequestBody ShelfPinRequestVO request) {
        return Result.ok(shelfService.pin(request.getRepoId(), request.isPinned()));
    }

    @Operation(summary = "取消某一类标记", description = "只删这一种类型，不动这个仓库的其它标记")
    @DeleteMapping("/item")
    public Result<Void> remove(
            @Parameter(description = "仓库主键") @RequestParam Long repoId,
            @Parameter(description = "标记类型：READ / FAVORITE / READ_LATER / NOT_INTERESTED")
            @RequestParam String type) {
        shelfService.remove(repoId, type);
        return Result.ok();
    }
}

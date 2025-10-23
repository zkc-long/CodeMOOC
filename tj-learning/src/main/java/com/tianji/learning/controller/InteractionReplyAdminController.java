package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;
import com.tianji.learning.service.IInteractionReplyService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 互动问题的回答或评论 前端控制器
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-22
 */
@Api(tags = "回答或评论相关接口-管理端")
@RestController
@RequestMapping("/admin/replies")
@RequiredArgsConstructor
public class InteractionReplyAdminController {

    private final IInteractionReplyService replyService;

    /**
     * 分页查询回答或评论列表-管理端
     * @param query 互动回答分页查询条件
     * @return 互动回答或评论列表-管理端
     * isAdmin为true表示管理端
     */
    @ApiOperation("分页查询回答或评论列表-管理端")
    @GetMapping("/page")
    public PageDTO<ReplyVO> queryReplyVOPageAdmin(ReplyPageQuery query) {
        return replyService.queryReplyPage(query, true);
    }

    /**
     * 隐藏或显示回答或评论-管理端
     * @param id 回答或评论id
     * @param hidden 是否隐藏
     */
    @ApiOperation("隐藏或显示回答或评论-管理端")
    @PutMapping("/{id}/hidden/{hidden}")
    public void hiddenReplyAdmin(@PathVariable("id") Long id, @PathVariable("hidden") Boolean hidden) {
        replyService.hiddenReplyAdmin(id, hidden);
    }

    /**
     * 根据id查询回答或评论详情-管理端
     * @param id 互动回答或评论id
     * @return 互动回答或评论详情-管理端
     */
    @ApiOperation("根据id查询回答或评论详情-管理端")
    @GetMapping("/{id}")
    public ReplyVO queryReplyVOByIdAdmin(@PathVariable("id") Long id) {
        return replyService.queryReplyVOByIdAdmin(id);
    }
}

package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.ReplyDTO;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;
import com.tianji.learning.service.IInteractionReplyService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 互动问题的回答或评论 前端控制器
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-22
 */
@Api(tags = "回答或评论相关接口-用户端")
@RestController
@RequestMapping("/replies")
@RequiredArgsConstructor
public class InteractionReplyController {

    private final IInteractionReplyService replyService;

    /**
     * 新增回答或评论
     * @param dto 互动回答信息
     */
    @ApiOperation("新增回答或评论")
    @PostMapping
    public void saveReply(@RequestBody @Validated ReplyDTO dto) {
        replyService.saveReply(dto);
    }

    /**
     * 分页查询回答或评论列表-用户端
     * @param query 互动回答分页查询条件
     * @return 互动回答或评论列表-用户端
     * isAdmin为false表示用户端
     */
    @ApiOperation("分页查询回答或评论列表-用户端")
    @GetMapping("/page")
    public PageDTO<ReplyVO> queryReplyVOPage(ReplyPageQuery query) {
        return replyService.queryReplyPage(query, false);
    }
}

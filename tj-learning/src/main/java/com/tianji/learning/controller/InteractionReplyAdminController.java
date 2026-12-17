package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;
import com.tianji.learning.service.IInteractionReplyService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RequiredArgsConstructor
@Api(tags = "管理端回答或评论相关接口")
@RestController
@RequestMapping("/admin/replies")
public class InteractionReplyAdminController {

    private final IInteractionReplyService replyService;

    @ApiOperation("分页查询回答和评论-管理端")
    @GetMapping("/page")
    public PageDTO<ReplyVO> queryReplyOrAnswerPageAdmin(ReplyPageQuery query){
        return replyService.queryReplyOrAnswerPage(query, Boolean.TRUE);
    }

    @ApiOperation("设置评论是否隐藏")
    @PutMapping("/{id}/hidden/{hidden}")
    public void setQuestionHidden(@PathVariable("id") Long id, @PathVariable("hidden") Boolean hidden){
        replyService.setQuestionHidden(id, hidden);
    }
}

package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.service.InteractionQuestionService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/questions")
@Api(tags = "管理端相关接口")
@RequiredArgsConstructor
public class InteractionQuestionAdminController {

    private final InteractionQuestionService questionService;

    @ApiOperation("分页查询问题-管理端")
    @GetMapping("/page")
    public PageDTO<QuestionAdminVO> queryQuestionPageAdmin(QuestionAdminPageQuery query){
        return questionService.queryQuestionPageAdmin(query);
    }

    @ApiOperation("根据id获取互动问题")
    @GetMapping("/{id}")
    public QuestionAdminVO queryQuestionById(@PathVariable("id") Long id){
        return questionService.queryQuestionByIdAdmin(id);
    }

    @ApiOperation("设置互动问题是否隐藏")
    @PutMapping("/{id}/hidden/{hidden}")
    public void setQuestionHidden(@PathVariable("id") Long id, @PathVariable("hidden") Boolean hidden){
        questionService.setQuestionHidden(id, hidden);
    }
}

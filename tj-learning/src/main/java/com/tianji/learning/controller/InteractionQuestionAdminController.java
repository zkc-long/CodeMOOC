package com.tianji.learning.controller;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.service.IInteractionQuestionService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 互动提问的问题表 前端控制器
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-22
 */
@Api(tags = "互动问题相关接口-管理端")
@RestController
@RequestMapping("/admin/questions")
@RequiredArgsConstructor
public class InteractionQuestionAdminController {

    private final IInteractionQuestionService questionService;

    /**
     * 分页查询问题列表-管理端
     * @param query 互动问题管理端分页查询条件
     * @return 互动问题列表
     */
    @ApiOperation("分页查询问题列表-管理端")
    @GetMapping("/page")
    public PageDTO<QuestionAdminVO> queryQuestionAdminVOPage(QuestionAdminPageQuery query) {
        return questionService.queryQuestionPageAdmin(query);
    }

    /**
     * 隐藏或显示问题-管理端
     * @param id 问题id
     * @param hidden 是否隐藏
     */
    @ApiOperation("隐藏或显示问题-管理端")
    @PutMapping("/{id}/hidden/{hidden}")
    public void hiddenQuestionAdmin(@PathVariable("id") Long id, @PathVariable("hidden") Boolean hidden) {
        questionService.hiddenQuestionAdmin(id, hidden);
    }

    /**
     * 根据id查询问题详情-管理端
     * @param id 问题id
     * @return 问题详情
     */
    @ApiOperation("根据id查询问题详情-管理端")
    @GetMapping("/{id}")
    public QuestionAdminVO queryQuestionAdminVOById(@PathVariable("id") Long id) {
        return questionService.queryQuestionAdminVOById(id);
    }
}

package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionVO;
import com.tianji.learning.service.IInteractionQuestionService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 互动提问的问题表 前端控制器
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-22
 */
@Api(tags = "互动问题相关接口")
@RestController
@RequestMapping("/questions")
@RequiredArgsConstructor
public class InteractionQuestionController {

    private final IInteractionQuestionService questionService;

    /**
     * 新增互动问题
     * @param dto 互动问题表单信息
     */
    @ApiOperation("新增互动问题")
    @PostMapping
    public void saveQuestion(@Validated @RequestBody QuestionFormDTO dto) {
        questionService.saveQuestion(dto);
    }

    /**
     * 修改互动问题
     * @param id 互动问题id
     * @param dto 互动问题表单信息
     * 请求体数据不包含所有的表单属性，有的字段不需要检验，所以不加@Validated，有需要检验的手动检验
     */
    @ApiOperation("修改互动问题")
    @PutMapping("/{id}")
    public void updateQuestion(@PathVariable Long id, @RequestBody QuestionFormDTO dto) {
        questionService.updateQuestion(id, dto);
    }

    /**
     * 分页查询互动问题-用户端
     * @param query 互动问题分页查询条件
     * @return 互动问题列表
     */
    @ApiOperation("分页查询互动问题-用户端")
    @GetMapping("/page")
    public PageDTO<QuestionVO> queryQuestionPage(QuestionPageQuery query) {
        return questionService.queryQuestionPage(query);
    }

    /**
     * 根据id查询问题详情-用户端
     * @param id 问题id
     * @return 问题详情
     */
    @ApiOperation("根据id查询问题详情-用户端")
    @GetMapping("/{id}")
    public QuestionVO queryQuestById(@PathVariable Long id) {
        return questionService.queryQuestById(id);
    }

    /**
     * 根据id删除当前用户问题
     * @param id 问题id
     */
    @ApiOperation("根据id删除当前用户问题")
    @DeleteMapping("/{id}")
    public void deleteQuestionById(@PathVariable Long id) {
        questionService.deleteQuestionById(id);
    }
}

package com.tianji.learning.controller;


import com.tianji.common.domain.R;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.LearningPlanDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;
import com.tianji.learning.service.ILearningLessonService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Api(tags = "我的课程相关接口")
@RestController
@RequestMapping("/lessons")
@RequiredArgsConstructor // 自动注入注解
public class LearningLessonController {

    private final ILearningLessonService lessonService;

    @ApiOperation("分页查询我的课表")
    @GetMapping("/page")
    public PageDTO<LearningLessonVO> queryMyLessons(PageQuery  pageQuery) {
        return lessonService.queryMyLessons(pageQuery);
    }

    @ApiOperation("查询正在学习的课程")
    @GetMapping("/now")
    public List<LearningLessonVO> nowLessons(){
        return lessonService.getNowLessons();
    }

    @ApiOperation("用户是否拥有该课程并返回学习进度")
    @GetMapping("/{courseId}")
    public LearningLessonVO getLessonStatus(@ApiParam(value = "课程id", example = "1") @PathVariable Long courseId){
        return lessonService.getByCourceId(courseId);
    }

    @ApiOperation("用户手动删除当前课程")
    @DeleteMapping("/{courseId}")
    public void deleteLesson(@PathVariable Long courseId){
        Long user = UserContext.getUser();
        lessonService.removeByCourseId(user, courseId);
    }

    @ApiOperation("校验当前用户是否可以学习当前课程")
    @GetMapping("/{courseId}/valid")
    public Long isLessonValid(@PathVariable Long courseId){
        return lessonService.isLessonValid(courseId);
    }

    @ApiOperation("查询该课程的报名人数")
    @GetMapping("/{courseId}/count")
    public Integer countLessonLearnings(@ApiParam(value = "课程id", example = "1") @PathVariable Long courseId){
       return lessonService.countLessonLearnings(courseId);
    }

    @ApiOperation("创建或修改学习计划")
    @PostMapping("/plans")
    public void createOrUpdateLessonPlans(@Valid /* 参数校验 */ @RequestBody LearningPlanDTO plansDTO){
        lessonService.createOrUpdateLessonPlans(plansDTO.getCourseId(), plansDTO.getFreq());
    }

    @ApiOperation("查询我的学习计划")
    @GetMapping("/plans")
    public LearningPlanPageVO getMyPlansPage(PageQuery query){
        return lessonService.queryMyPlans(query);
    }
}

package com.tianji.learning.controller;


import com.tianji.api.dto.leanring.LearningLessonDTO;
import com.tianji.learning.domain.dto.LearningRecordFormDTO;
import com.tianji.learning.service.ILearningRecordService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Api(tags = "学习记录相关接口")
@RestController
@RequestMapping("/lessons-records")
@RequiredArgsConstructor // 自动注入注解
public class LessonsRecordsController {

    private final ILearningRecordService learningRecordService;

    @ApiOperation("查询指定课程的学习记录")
    @GetMapping("/course/{courseId}")
    public LearningLessonDTO queryLearningRecordByCourse(
           @ApiParam(value = "课程id", example = "2") @PathVariable("courseId") Long courseId){
        return learningRecordService.queryLearningRecordsByCourse(courseId);
    }

    @PostMapping
    @ApiOperation("添加学习记录")
    public void addLearningRecord(@RequestBody LearningRecordFormDTO DTO){
        learningRecordService.addLearningRecord(DTO);
    }
}

package com.tianji.learning.mapper;

import com.tianji.learning.domain.po.LearningLesson;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

/**
* @author Administrator
* @description 针对表【learning_lesson(学生课程表)】的数据库操作Mapper
* @createDate 2026-10-13 09:22:57
* @Entity com.tianji.learning.domin.po.LearningLesson
*/
public interface LearningLessonMapper extends BaseMapper<LearningLesson> {

    Integer queryTotalPlan(@Param("userId") Long user);
}





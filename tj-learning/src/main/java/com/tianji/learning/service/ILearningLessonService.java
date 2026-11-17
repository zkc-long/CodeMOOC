package com.tianji.learning.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.learning.domain.po.LearningLesson;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;
import org.hibernate.validator.constraints.Range;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.util.List;

/**
* @author Administrator
* @description 针对表【learning_lesson(学生课程表)】的数据库操作Service
* @createDate 2026-10-13 09:22:57
*/

public interface ILearningLessonService extends IService<LearningLesson> {

    void addUserLesson(Long userId, List<Long> lessonIds);

    PageDTO<LearningLessonVO> queryMyLessons(PageQuery pageQuery);

    List<LearningLessonVO> getNowLessons();

    LearningLessonVO getByCourceId(Long courseId);

    void removeByCourseId(Long user, Long courseId);

    void removeLessons(Long userId, List<Long> courseIds);

    Long isLessonValid(Long courseId);

    Integer countLessonLearnings(Long courseId);

    LearningLesson queryByUserIdAndCourseId(Long user, Long courseId);

    void createOrUpdateLessonPlans(@NotNull @Min(1) Long courseId, @NotNull @Range(min = 1, max = 50) Integer freq);

    LearningPlanPageVO queryMyPlans(PageQuery query);
}

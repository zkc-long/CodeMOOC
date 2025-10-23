package com.tianji.learning.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.learning.domain.dto.LearningPlanDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;

import java.util.List;

/**
 * <p>
 * 学生课程表 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-16
 */
public interface ILearningLessonService extends IService<LearningLesson> {

    /**
     * 添加课程到课表
     * @param userId 用户id
     * @param courseIds 课程id集合
     */
    void addUserLessons(Long userId, List<Long> courseIds);

    /**
     * 分页查询我的课表
     * @param query 查询参数
     * @return 分页查询结果
     */
    PageDTO<LearningLessonVO> queryMyLessons(PageQuery query);

    /**
     * 查询正在学习的课程
     * @return 正在学习的课程
     */
    LearningLessonVO queryMyCurrentLesson();

    /**
     * 删除课表中课程
     * @param userId 用户id
     * @param courseId 课程id
     */
    void deleteCourseFromLesson(Long userId, Long courseId);

    /**
     * 校验当前用户是否可以学习当前课程
     * @param courseId 课程id
     * @return lessonId，如果是报名了则返回lessonId，否则返回空
     */
    Long isLessonValid(Long courseId);

    /**
     * 查询用户课表中指定课程状态
     * @param courseId 课程id
     * @return 课程状态
     */
    LearningLessonVO queryLessonByCourseId(Long courseId);

    /**
     * 统计课程学习人数
     * @param courseId 课程id
     * @return 学习人数
     */
    Integer countLearningLessonByCourse(Long courseId);

    /**
     * 创建学习计划
     * @param dto 学习计划表单实体(课程表id、每周学习频率)
     */
    void createLearningPlan(LearningPlanDTO dto);

    /**
     * 查询我的学习计划
     * @param query 分页参数
     * @return 学习计划分页统计结果
     */
    LearningPlanPageVO queryMyPlans(PageQuery query);
}

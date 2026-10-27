package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.service.ILearningLessonService;
import com.tianji.learning.mapper.LearningLessonMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
* @author Administrator
* @description 针对表【learning_lesson(学生课程表)】的数据库操作Service实现
* @createDate 2026-10-13 09:22:57
*/
@Service
@RequiredArgsConstructor
public class ILearningLessonServiceImpl extends ServiceImpl<LearningLessonMapper, LearningLesson>
    implements ILearningLessonService {

    private final CourseClient courseClient;

    @Override
    @Transactional
    public void addUserLesson(Long userId, List<Long> lessonIds) {
        // 查询课程有效期
        List<CourseSimpleInfoDTO> cInfoList = courseClient.getSimpleInfoList(lessonIds);
        if(CollUtils.isEmpty(cInfoList)){
            log.error("课程信息不存在");
            return;
        }
        // 处理LearningLesson数据
        List<LearningLesson> list = new ArrayList<>(cInfoList.size());
        cInfoList.forEach(c -> {
            LearningLesson lesson = new LearningLesson();
            Integer validDuration = c.getValidDuration();
            if(validDuration != null && validDuration > 0){
                LocalDateTime now = LocalDateTime.now();
                lesson.setCreateTime(now);
                lesson.setExpireTime(now.plusMonths(validDuration));
            }
            lesson.setUserId(userId);
            lesson.setCourseId(c.getId());
            list.add(lesson);
        });
        this.saveBatch(list);
    }

    @Override
    public PageDTO<LearningLessonVO> queryMyLessons(PageQuery pageQuery) {
        // 获取登录用户
        Long user = UserContext.getUser();
        // 分页查询
        Page<LearningLesson> page = lambdaQuery()
                .eq(LearningLesson::getUserId, user) // 查询条件
                .page(pageQuery.toMpPage("latest_learn_time",false)); // 设置默认排序字段
        List<LearningLesson> records = page.getRecords(); // 获取分页数据
        if(CollUtils.isEmpty(records)){
            return PageDTO.empty(page);
        }
        // 查询课程信息
        // 1. 获取课程id集合
        Set<Long> cids = records.stream().map(LearningLesson::getCourseId).collect(Collectors.toSet());
        // 2. 查询信息
        List<CourseSimpleInfoDTO> cInfoList = courseClient.getSimpleInfoList(cids);
        if(CollUtils.isEmpty(cInfoList)){
            throw new BadRequestException("课程信息不存在");
        }
        // 3. 处理成MAP方便获取信息
        Map<Long, CourseSimpleInfoDTO> cMap = cInfoList.stream()
                .collect(Collectors.toMap(CourseSimpleInfoDTO::getId, c -> c));
        // 封装VO
        List<LearningLessonVO> list = new ArrayList<>(cInfoList.size());
        records.forEach(l -> {
            LearningLessonVO learningLessonVO = BeanUtils.copyBean(l, LearningLessonVO.class);
            // 获取课程信息填充VO
            CourseSimpleInfoDTO courseSimpleInfoDTO = cMap.get(l.getCourseId());
            learningLessonVO.setCourseName(courseSimpleInfoDTO.getName());
            learningLessonVO.setCourseCoverUrl(courseSimpleInfoDTO.getCoverUrl());
            learningLessonVO.setSections(courseSimpleInfoDTO.getSectionNum());
            list.add(learningLessonVO);
        });
        return PageDTO.of(page, list);
    }

    @SuppressWarnings("unchecked")
    @Override
    public List<LearningLessonVO> getNowLessons() {
        Long user = UserContext.getUser();
        LambdaQueryWrapper<LearningLesson> wrapper =new LambdaQueryWrapper<>();
        wrapper.eq(LearningLesson::getUserId, user)
                .orderByDesc(LearningLesson::getLatestLearnTime);

        Page<LearningLesson> page = new Page<>(1, 3);

        // 使用分页查询
        Page<LearningLesson> resultPage = page(page, wrapper);
        List<LearningLesson> list = resultPage.getRecords();

        return BeanUtils.copyList(list, LearningLessonVO.class);
    }

    @Override
    public LearningLessonVO getByCourceId(Long courseId) {
        Long user = UserContext.getUser();
        if(user==null || courseId==null){
            return null;
        }
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, user)
                .eq(LearningLesson::getCourseId, courseId)
                .one();

        //用户不存在该课程
        if(lesson == null){
            return null;
        }
        //该课程非永久有效且已经过期
        if(lesson.getExpireTime() != null && LocalDateTime.now().isAfter(lesson.getExpireTime())){
            return  null;
        }
        return BeanUtils.copyBean(lesson, LearningLessonVO.class);
    }

    @Override
    public void removeByCourseId(Long user, Long courseId) {
        lambdaUpdate()
                .eq(LearningLesson::getUserId, user)
                .eq(LearningLesson::getCourseId, courseId)
                .remove();
    }

    @Override
    public void removeLessons(Long userId, List<Long> courseIds) {
        LambdaUpdateWrapper<LearningLesson> wrapper = Wrappers.<LearningLesson>lambdaUpdate()
                .eq(LearningLesson::getUserId, userId)
                .in(LearningLesson::getCourseId, courseIds);
        this.remove(wrapper);
    }

    @Override
    public Long isLessonValid(Long courseId) {
        Long user = UserContext.getUser();
        if(user==null || courseId==null){
            return null;
        }
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, user)
                .eq(LearningLesson::getCourseId, courseId)
                .one();
        //用户不存在该课程
        if(lesson==null){
            return null;
        }
        //该课程非永久有效且已经过期
        if(lesson.getExpireTime() != null && LocalDateTime.now().isAfter(lesson.getExpireTime())){
            lambdaUpdate().eq(LearningLesson::getUserId, user)
                    .eq(LearningLesson::getCourseId, courseId)
                    .set(LearningLesson::getStatus, LessonStatus.EXPIRED);
            return  null;
        }
        return lesson.getId();
    }

    @Override
    public Integer countLessonLearnings(Long courseId) {
        return lambdaQuery()
                .eq(LearningLesson::getCourseId, courseId)
                .count();
    }
}





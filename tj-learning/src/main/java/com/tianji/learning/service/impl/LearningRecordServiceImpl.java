package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.leanring.LearningLessonDTO;
import com.tianji.api.dto.leanring.LearningRecordDTO;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.exceptions.DbException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.LearningRecordFormDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.enums.SectionType;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import com.tianji.learning.service.ILearningRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.utils.LearningRecordDelayTaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


import static org.checkerframework.checker.units.qual.Prefix.one;

/**
 * <p>
 * 学习记录表 服务实现类
 * </p>
 *
 * @author fenny
 * @since 2023-11-21
 */
@Service
@RequiredArgsConstructor
public class LearningRecordServiceImpl extends ServiceImpl<LearningRecordMapper, LearningRecord> implements ILearningRecordService {

    private final ILearningLessonService learningLessonService;

    private final CourseClient courseClient;

    private final LearningRecordDelayTaskHandler handler;


    @Override
    public LearningLessonDTO queryLearningRecordsByCourse(Long courseId) {
//        获取用户
        Long user = UserContext.getUser();
//        查询课表
        LearningLesson learningLesson = learningLessonService.queryByUserIdAndCourseId(user, courseId);
        if(null == learningLesson){
            return null;
        }
//        查询学习记录
        List<LearningRecord> records = lambdaQuery()
                .eq(LearningRecord::getLessonId, learningLesson.getId())
                .list();
//        封装结果
        LearningLessonDTO learningLessonDTO = new LearningLessonDTO();
        learningLessonDTO.setId(learningLesson.getId());
        learningLessonDTO.setLatestSectionId(learningLesson.getLatestSectionId());
        learningLessonDTO.setRecords(BeanUtils.copyList(records, LearningRecordDTO.class));
        return learningLessonDTO;
    }

    @Override
    @Transactional
    public void addLearningRecord(LearningRecordFormDTO dto) {
//        获取登录用户
        Long user = UserContext.getUser();
//        处理学习记录
        boolean finished = false;
        if(dto.getSectionType() == SectionType.VIDEO){
//        - 处理视频
            finished = handleVideoRecords(user, dto);
        }else{
//        - 处理考试
            finished = handleExamRecords(user, dto);
        }
        if(!finished){
//            没有新学完的小结
            return;
        }
//        处理课表数据
        handleLearningLessonsChanges(dto);
    }


    /*
        对课表信息进行修改
     */
    private void handleLearningLessonsChanges(LearningRecordFormDTO dto) {
//        查询课表
        LearningLesson lesson = learningLessonService.getById(dto.getLessonId());
        if(null == lesson){
            throw new BizIllegalException("课程不存在，无法更新");
        }
//        判断是否有新完成小节
        boolean isFinished = false;
            CourseFullInfoDTO cInfo = courseClient.getCourseInfoById(lesson.getCourseId(), false, false);
            if(null == cInfo) {
                throw new BizIllegalException("课程不存在，无法更新");
            }
//        比较是否完成课程
            isFinished  = lesson.getLearnedSections() + 1 >= cInfo.getSectionNum();
        learningLessonService.lambdaUpdate()
                .eq(LearningLesson::getId, lesson.getId())
                .set(lesson.getLatestSectionId() == 0, LearningLesson::getStatus, LessonStatus.LEARNING.getValue())
                .set(isFinished, LearningLesson::getStatus, LessonStatus.FINISHED.getValue())
                .setSql("learned_sections = learned_sections + 1")
                .update();
    }

    private boolean handleExamRecords(Long user, LearningRecordFormDTO dto) {
//        转换dto
        LearningRecord learningRecord = BeanUtils.copyProperties(dto, LearningRecord.class);
        learningRecord.setUserId(user);
        learningRecord.setFinished(true);
        learningRecord.setFinishTime(dto.getCommitTime());
//        写入数据库
        boolean save = save(learningRecord);
        if(!save){
            throw new DbException("新增考试记录失败");
        }
        return true;
    }


    /*
        判断视频课程是否完成学习
     */
    private boolean handleVideoRecords(Long user, LearningRecordFormDTO dto) {
//        查询旧的学习记录
        LearningRecord record = queryOldRecord(dto);
        if(null == record){
//        不存在
            LearningRecord learningRecord = BeanUtils.copyProperties(dto, LearningRecord.class);
            learningRecord.setUserId(user);
            learningRecord.setUpdateTime(dto.getCommitTime());
            boolean save = save(learningRecord);
            if(!save){
                throw new DbException("新增学习记录失败");
            }
            handler.addLearningRecordTask(learningRecord);
            return false; // 首次提交视频记录
        }else{
//        存在
//        - 是否首次完成
          boolean finished = !record.getFinished()
                  && dto.getMoment() * 2 >= dto.getDuration();
          if(!finished){
//              更新缓存
              LearningRecord New = new LearningRecord();
              New.setMoment(dto.getMoment());
              New.setId(record.getId());
              New.setLessonId(record.getLessonId());
              New.setSectionId(record.getSectionId());
              New.setFinished(record.getFinished());
              handler.addLearningRecordTask(New);
              return false;
          }
          boolean update = lambdaUpdate()
              .eq(LearningRecord::getId, record.getId())
              .set(LearningRecord::getMoment, dto.getMoment())
              .set(LearningRecord::getFinished, true)
              .set(LearningRecord::getFinishTime, dto.getCommitTime())
              .update();
          if(!update){
              throw new DbException("学习记录更新失败");
          }
//            清理缓存
          handler.cleanRecordCache(dto.getLessonId(), dto.getSectionId());
          return true;
        }
    }

    private LearningRecord queryOldRecord(LearningRecordFormDTO dto) {
//        查询缓存
        LearningRecord record = handler.readRecordCache(dto.getLessonId(),dto.getSectionId());
        if(null != record){
            return record;
        }
//        查询数据库
        record = lambdaQuery()
                .eq(LearningRecord::getLessonId, dto.getLessonId())
                .eq(LearningRecord::getSectionId, dto.getSectionId())
                .one();
        if(null == record){
         return null;
        }
//        写缓存
        handler.addLearningRecordTask(record);
        return record;
    }
}

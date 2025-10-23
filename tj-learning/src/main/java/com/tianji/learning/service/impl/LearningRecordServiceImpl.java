package com.tianji.learning.service.impl;

import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.leanring.LearningLessonDTO;
import com.tianji.api.dto.leanring.LearningRecordDTO;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.exceptions.DbException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.LearningRecordFormDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.enums.SectionType;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.mq.message.SignInMessage;
import com.tianji.learning.service.ILearningLessonService;
import com.tianji.learning.service.ILearningRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.utils.LearningRecordDelayTaskHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.validation.constraints.NotNull;
import java.util.List;

/**
 * <p>
 * 学习记录表 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-18
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LearningRecordServiceImpl extends ServiceImpl<LearningRecordMapper, LearningRecord> implements ILearningRecordService {

    private final ILearningLessonService lessonService;
    private final CourseClient courseClient;
    private final LearningRecordDelayTaskHandler taskHandler;
    private final RabbitMqHelper mqHelper;

    /**
     * 查询当前用户指定课程的学习进度
     * @param courseId 课程id
     * @return 课表信息、学习记录及进度信息
     */
    public LearningLessonDTO queryLearningRecordByCourse(Long courseId) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询课表信息  条件：userId和courseId
        //select * from learning_lesson where user_id = #{userId} and course_id = #{courseId}
        LearningLesson lesson = lessonService.lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .one();  //联合唯一索引，最多只能查出一条数据
        if (lesson == null) {
            throw new BizIllegalException("该课程未加入课表");
        }

        //3.查询学习记录  条件：lessonId和userId(可以省略)
        //select * from learning_record where lesson_id = #{lessonId} and user_id = #{userId}
        List<LearningRecord> recordList = lambdaQuery()
                .eq(LearningRecord::getLessonId, lesson.getId())
                .eq(LearningRecord::getUserId, userId)  //这个条件可以省略，因为lessonId是联合索引相当于是userId+courseId
                .list();

        //4.封装结果返回
        LearningLessonDTO dto = new LearningLessonDTO();
        dto.setId(lesson.getId());  //课表id
        dto.setLatestSectionId(lesson.getLatestSectionId());  //最近学习的小节id
        List<LearningRecordDTO> dtoList = BeanUtils.copyList(recordList, LearningRecordDTO.class);
        dto.setRecords(dtoList);
        return dto;
    }

    /**
     * 提交学习记录
     * @param dto 学习记录
     * 分为两大阶段，分别是：处理学习记录阶段和处理课表数据阶段
     */
    public void addLearningRecord(LearningRecordFormDTO dto) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.处理学习记录
        boolean isFinish = false;  //代表本小节是否已学完，先初始化为未学完
        if (dto.getSectionType().equals(SectionType.VIDEO)) {
            //2.1.提交视频学习记录(如果小节类型为视频)
            isFinish = handleVideoRecord(userId, dto);
        }else {
            //2.2.提交考试学习记录(如果小节类型为考试)
            isFinish = handleExamRecord(userId, dto);
        }

        //3.同步处理课表数据
        if (!isFinish) {  //如果本小节不是第一次学完，不用同步处理课表数据
            return;
        }
        handleLessonData(dto);

        //4.保存积分(发送消息到mq)
        //第3步如果本小节不是第一次学完就直接return了，走到这一步一定是第一次学完
        mqHelper.send(
                MqConstants.Exchange.LEARNING_EXCHANGE,
                MqConstants.Key.LEARN_SECTION,
                SignInMessage.of(userId, 10));
    }

    /**
     * 同步处理课表数据
     * @param dto 学习记录
     */
    private void handleLessonData(LearningRecordFormDTO dto) {
        //1.查询课表信息(从learning_lesson表中查)  条件：lessonId主键
        LearningLesson lesson = lessonService.lambdaQuery()
                .eq(LearningLesson::getId, dto.getLessonId())
                .one();
        if (lesson == null) {
            throw new BizIllegalException("课表不存在");
        }

        //2.远程调用课程服务，查询课程信息(小节总数，从course表中查)
        CourseFullInfoDTO cinfo = courseClient
                .getCourseInfoById(lesson.getCourseId(), false, false);
        if (cinfo == null) {
            throw new BizIllegalException("课程不存在");
        }
        Integer sectionNum = cinfo.getSectionNum();  //该课程的小节总数

        //3.判断该用户是否学完该课程的全部小节
        Integer learnedSections = lesson.getLearnedSections();  //该已学课程完的小节数量
        boolean allFinished = learnedSections + 1 >= sectionNum;

        //4.更新课表数据(更新learning_lesson表)
        lessonService.lambdaUpdate()
                //如果课表状态为未开始，则更新为学习中，下面两种写法都可以
                .set(lesson.getStatus() == LessonStatus.NOT_BEGIN, LearningLesson::getStatus, LessonStatus.LEARNING)
                //.set(lesson.getLearnedSections() == 0, LearningLesson::getStatus, LessonStatus.LEARNING.getValue())

                //如果allFinish为true，即用户已学完该课程的全部小节，则更新为已学完
                .set(allFinished, LearningLesson::getStatus, LessonStatus.FINISHED)

                .set(LearningLesson::getLatestSectionId, dto.getSectionId())
                .set(LearningLesson::getLatestLearnTime, dto.getCommitTime())

                //如果isFinish为true，则更新已学小节数量+1，下面这种写法和上面一样但是更推荐写sql语句
                //.set(isFinish, LearningLesson::getLearnedSections, lesson.getLearnedSections() + 1)
                .setSql("learned_sections = learned_sections + 1")

                .eq(LearningLesson::getId, lesson.getId())
                .update();
    }

    /**
     * 处理视频学习记录
     * @param userId 用户id
     * @param dto 学习记录
     * @return 该小节是否是第一次学完，是第一次学完返回true(后续课表已学习小节数量+1)，否则返回false
     */
    private boolean handleVideoRecord(Long userId, LearningRecordFormDTO dto) {
        //1.查询旧的视频学习记录(从learning_record表中查)  条件：userId(可以省略)和lessonId和sectionId
        LearningRecord learningRecord = queryOldRecord(dto.getLessonId(), dto.getSectionId());
//        LearningRecord learningRecord = lambdaQuery()
//                .eq(LearningRecord::getUserId, userId)  //可以省略
//                .eq(LearningRecord::getLessonId, dto.getLessonId())  //课表id
//                .eq(LearningRecord::getSectionId, dto.getSectionId())  //小节id
//                .one();

        //2.判断旧的视频学习记录是否存在
        if (learningRecord == null) {
            //3.如果不存在则新增视频学习记录
            //3.1.将dto转换为po
            LearningRecord record = BeanUtils.copyBean(dto, LearningRecord.class);
            //3.2.填充数据
            record.setUserId(userId);  //添加用户id
            //finished字段的默认值是false，所以这里不需要设置finished和finishTime字段
            //3.3.新增视频学习记录(存入learning_record表中)
            boolean success = save(record);
            if (!success) {
                throw new DbException("新增视频学习记录失败");
            }
            return false;  //成功新增视频学习记录，该小节一定未学完
        }

        //4.如果存在则更新视频学习记录(更新learning_record表)  更新字段：moment，finished，finishTime
        //4.1.判断本小节是否是第一次学完(旧状态是未完成，本次播放进度超50%)  isFirstFinished为true代表是第一次学完
        boolean isFirstFinished = !learningRecord.getFinished() && dto.getMoment() * 2 >= dto.getDuration();
        //4.2.如果不是第一次学完，将学习记录缓存到Redis中，并提交延迟检测任务(异步延迟更新视频学习记录)
        if (!isFirstFinished) {
            LearningRecord record = new LearningRecord();
            record.setLessonId(dto.getLessonId());
            record.setSectionId(dto.getSectionId());
            record.setId(learningRecord.getId());
            record.setMoment(dto.getMoment());
            record.setFinished(learningRecord.getFinished());
            taskHandler.addLearningRecordTask(record);
            return false;
        }

        //4.3.如果是第一次学完，同步更新视频学习记录
        boolean success = lambdaUpdate()
                .set(LearningRecord::getMoment, dto.getMoment())
                //set方法可以传两个或者三个参数，两个参数就是直接更新
                //三个参数就是判断第一个参数是否为true，如果是则更新第二个参数的值
                .set(LearningRecord::getFinished, true)
                .set(LearningRecord::getFinishTime, dto.getCommitTime())
                .eq(LearningRecord::getId, learningRecord.getId())  //根据主键id更新
                .update();
        if (!success) {
            throw new DbException("同步更新视频学习记录失败");
        }
        //4.4.删除Redis缓存
        taskHandler.cleanRecordCache(dto.getLessonId(), dto.getSectionId());
        return true;  //成功同步更新视频学习记录，该小节一定是第一次学完
    }

    /**
     * 查询旧的视频学习记录
     * @param lessonId 课表id
     * @param sectionId 小节id
     * @return 旧的视频学习记录
     */
    private LearningRecord queryOldRecord(@NotNull(message = "课表id不能为空") Long lessonId, @NotNull(message = "节的id不能为空") Long sectionId) {
        //1.查询缓存
        LearningRecord cache = taskHandler.readRecordCache(lessonId, sectionId);

        //2.如果命中，直接返回
        if (cache != null) {
            return cache;
        }

        //3.如果未命中，查询数据库
        LearningRecord dbRecord = lambdaQuery()
                .eq(LearningRecord::getLessonId, lessonId)  //课表id
                .eq(LearningRecord::getSectionId, sectionId)  //小节id
                .one();
        if (dbRecord == null) {  //如果没有这个判断，dbRecord为null，后续放入缓存会报空指针异常
            return null;
        }

        //4.放入缓存
        taskHandler.writeRecordCache(dbRecord);
        return dbRecord;
    }

    /**
     * 处理考试学习记录
     * @param userId 用户id
     * @param dto 学习记录
     * @return 该小节是否已学完，已学完返回true(后续课表已学习小节数量+1)，否则返回false
     */
    private boolean handleExamRecord(Long userId, LearningRecordFormDTO dto) {
        //1.将dto转换为po
        LearningRecord record = BeanUtils.copyBean(dto, LearningRecord.class);

        //2.填充数据
        record.setUserId(userId);  //添加用户id
        record.setFinished(true);  //一提交考试记录，就代表本小节已学完
        record.setFinishTime(dto.getCommitTime());  //完成考试学习的时间就是提交时间

        //3.新增考试学习记录(存入learning_record表中)
        boolean success = save(record);
        if (!success) {
            throw new DbException("新增考试学习记录失败");
        }
        return true;  //成功新增考试学习记录，该小节一定已学完
    }
}

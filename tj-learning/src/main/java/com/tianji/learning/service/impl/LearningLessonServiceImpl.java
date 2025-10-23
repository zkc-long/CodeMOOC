package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.client.course.CatalogueClient;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.course.CataSimpleInfoDTO;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.LearningPlanDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;
import com.tianji.learning.domain.vo.LearningPlanVO;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.enums.PlanStatus;
import com.tianji.learning.mapper.LearningLessonMapper;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 * 学生课程表 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-16
 */
@SuppressWarnings("ALL")  //忽略当前代码中的所有警告信息
@Service
@Slf4j
@RequiredArgsConstructor
public class LearningLessonServiceImpl extends ServiceImpl<LearningLessonMapper, LearningLesson> implements ILearningLessonService {

    final CourseClient courseClient;
    final CatalogueClient catalogueClient;
    final LearningRecordMapper recordMapper;  //注入Mapper而不是Service，防止循环注入报错

    /**
     * 添加课程到课表
     * @param userId 用户id
     * @param courseIds 课程id集合
     */
    @Transactional
    public void addUserLessons(Long userId, List<Long> courseIds) {
        //1.通过feign远程调用课程服务  查询课程有效期
        List<CourseSimpleInfoDTO> cInfoList = courseClient.getSimpleInfoList(courseIds);
        if (CollUtils.isEmpty(cInfoList)) {
            //课程不存在，无法添加
            log.error("课程信息不存在，无法添加到课表");
            return;
        }

        //2.循环遍历，封装po实体类，填充过期时间
        List<LearningLesson> list = new ArrayList<>(cInfoList.size());
        for (CourseSimpleInfoDTO cInfo : cInfoList) {
            LearningLesson lesson = new LearningLesson();
            //只需要给以下几个属性赋值，因为其他属性有默认值
            //2.1.填充userId和courseId
            lesson.setUserId(userId);
            lesson.setCourseId(cInfo.getId());
            //2.2.获取过期时间
            Integer validDuration = cInfo.getValidDuration();  //课程有效期 单位是月
            if (validDuration != null && validDuration > 0) {
                LocalDateTime now = LocalDateTime.now();
                lesson.setCreateTime(now);  //严格来说设置更好，不设置按数据库默认时间可能会有一点偏差
                lesson.setExpireTime(now.plusMonths(validDuration));
            }
            list.add(lesson);
        }

        //3.批量保存
        saveBatch(list);
    }

    /**
     * 分页查询我的课表
     * @param query 查询参数
     * @return 分页查询结果
     */
    public PageDTO<LearningLessonVO> queryMyLessons(PageQuery query) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.分页查询我的课表
        //select * from learning_lesson where user_id = #{userId} order by latest_learn_time desc limit 0, 5
        Page<LearningLesson> page = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)  //where user_id = #{userId}
                .page(query.toMpPage("latest_learn_time", false));
        List<LearningLesson> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }

        //3.远程调用课程服务查询课程信息，给vo中的课程名称、封面、章节数量赋值
        //3.1.获取课程id集合ids
        List<Long> courseIds = records.stream().map(LearningLesson::getCourseId).collect(Collectors.toList());
        //3.2.远程调用课程服务查询课程信息
        List<CourseSimpleInfoDTO> cinfos = courseClient.getSimpleInfoList(courseIds);
        if (CollUtils.isEmpty(cinfos)) {
            //课程不存在，无法添加
            throw new BizIllegalException("课程信息不存在");
        }
        //3.3.将cinfos 课程集合 转换为Map结构<课程id, 课程对象>
        Map<Long, CourseSimpleInfoDTO> infoDTOMap = cinfos.stream()
                .collect(Collectors.toMap(CourseSimpleInfoDTO::getId, c -> c));

        //4.将po中的数据封装到vo中
        List<LearningLessonVO> voList = new ArrayList<>();
        //4.1.循环遍历，把LearningLesson po对象转换成LearningLessonVO对象
        for (LearningLesson record : records) {
//            LearningLessonVO vo = new LearningLessonVO();
//            BeanUtils.copyProperties(record, vo);  //springframework提供的工具类

            //4.2.拷贝基础属性到vo中
            LearningLessonVO vo = BeanUtils.copyBean(record, LearningLessonVO.class);  //自定义工具类，少一步

//            普通写法，双重for循环，效率不高
//            for (CourseSimpleInfoDTO cinfo : cinfos) {
//                if (cinfo.getId().equals(record.getCourseId())) {
//                    vo.setCourseName(cinfo.getName());
//                    vo.setCourseCoverUrl(cinfo.getCoverUrl());
//                    vo.setSections(cinfo.getSectionNum());
//                }
//            }

            //4.3.获取课程信息，填充到vo中
            CourseSimpleInfoDTO infoDTO = infoDTOMap.get(record.getCourseId());
            if (infoDTO != null) {
                vo.setCourseName(infoDTO.getName());  //课程名称
                vo.setCourseCoverUrl(infoDTO.getCoverUrl());  //课程封面
                vo.setSections(infoDTO.getSectionNum());  //课程章节数量
            }
            voList.add(vo);
        }

        //5.返回结果
        return PageDTO.of(page, voList);
    }

    /**
     * 查询正在学习的课程
     * @return 正在学习的课程
     */
    public LearningLessonVO queryMyCurrentLesson() {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询当前用户最近学习的课程，按latest_learn_time降序排序(取第一条)，是正在学习中的(status=1)
        //sql:select * from learning_lesson where user_id = #{userId} and status = 1
        //                                  order by latest_learn_time desc limit 1
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getStatus, LessonStatus.LEARNING)
                .orderByDesc(LearningLesson::getLatestLearnTime)
                .last("limit 1")  //限制只取一条数据，last里面可以直接写sql语句
                .one();  //查询一条数据
        if (lesson == null) {
            return null;
        }

//        以前的写法
//        getOne(Wrappers.<LearningLesson>lambdaQuery()
//                        .eq(LearningLesson::getUserId, userId)
//                        .eq(LearningLesson::getStatus, LessonStatus.LEARNING)
//                        .orderByDesc(LearningLesson::getLatestLearnTime)
//                        .last("limit 1"));

        //3.远程调用课程服务查询课程信息，给vo中的课程名称、封面、章节数量赋值
        CourseFullInfoDTO cinfo = courseClient
                .getCourseInfoById(lesson.getCourseId(), false, false);
        if (cinfo == null) {
            throw new BizIllegalException("课程不存在");
        }

        //4.查询当前用户课表中，总已报名课程数
        //sql:select count(*) from learning_lesson where user_id = #{userId}
        Integer count = lambdaQuery().eq(LearningLesson::getUserId, userId).count();

        //5.通过feign远程调用课程服务，获取最近学习的小节名、最近学习的小节编号
        Long latestSectionId = lesson.getLatestSectionId();  //最近学习的小节id
        List<CataSimpleInfoDTO> cataSimpleInfoDTOS = catalogueClient
                .batchQueryCatalogue(CollUtils.singletonList(latestSectionId));  //只存放一个元素的集合
        if (CollUtils.isEmpty(cataSimpleInfoDTOS)) {
            throw new BizIllegalException("小节不存在");
        }

        //6.封装到vo返回
        LearningLessonVO vo = BeanUtils.copyBean(lesson, LearningLessonVO.class);
        vo.setCourseName(cinfo.getName());  //课程名称
        vo.setCourseCoverUrl(cinfo.getCoverUrl());  //课程封面
        vo.setSections(cinfo.getSectionNum());  //课程章节数量
        vo.setCourseAmount(count);  //总已报名课程数
        CataSimpleInfoDTO cataSimpleInfoDTO = cataSimpleInfoDTOS.get(0);
        vo.setLatestSectionName(cataSimpleInfoDTO.getName());  //最近学习的小节名
        vo.setLatestSectionIndex(cataSimpleInfoDTO.getCIndex());  //最近学习的小节编号

        return vo;
    }

    /**
     * 删除课表中课程
     * @param userId 用户id
     * @param courseId 课程id
     */
    public void deleteCourseFromLesson(Long userId, Long courseId) {
        //1.判断当前登录用户id是否为null
        //调用这个方法有两种情况：用户直接删除已失效的课程 -> 在controller中调用，没有获取用户id，只传了null值
        //                      用户退款后触发课表自动删除 -> 在listener中调用，直接获取了OrderBasicDTO中的用户id
        //listenCourseRefund已有健壮性判断，这里目的是在直接删除已失效的课程时，获取用户id
        if (userId == null) {
            userId = UserContext.getUser();
        }

        //2.删除课程
        //第一种写法：直接通过Wrappers.<LearningLesson>lambdaQuery()创建LambdaQueryWrapper对象，直接简洁
        remove(Wrappers.<LearningLesson>lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId));

        //第二种写法：先创建普通QueryWrapper对象，再通过.lambda()方法转换成LambdaQueryWrapper对象，多一次转换，冗余
//        remove(new QueryWrapper<LearningLesson>().lambda()
//                        .eq(LearningLesson::getUserId, userId)
//                        .in(LearningLesson::getCourseId, courseId));
    }

    /**
     * 校验当前用户是否可以学习当前课程
     * @param courseId 课程id
     * @return lessonId，如果是报名了则返回lessonId，否则返回空
     */
    public Long isLessonValid(Long courseId) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询当前用户的课表learning_lesson    条件:user_id  course_id
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .one();//联合唯一索引，最多只能查出一条数据
        if (lesson == null) {
            return null;
        }

        //3.校验课程是否过期
        LocalDateTime expireTime = lesson.getExpireTime();
        LocalDateTime now = LocalDateTime.now();
        if (expireTime != null && now.isAfter(expireTime)) {  //当前时间已经在过期时间之后，即过期
            return null;
        }

        return lesson.getId();
    }

    /**
     * 查询用户课表中指定课程状态
     * @param courseId 课程id
     * @return 课程状态
     */
    public LearningLessonVO queryLessonByCourseId(Long courseId) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询当前用户的课表learning_lesson    条件:user_id  course_id
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId)
                .one();//联合唯一索引，最多只能查出一条数据
        if (lesson == null) {
            return null;
        }

        //3.po转vo返回
        LearningLessonVO vo = BeanUtils.copyBean(lesson, LearningLessonVO.class);
        return vo;
    }

    /**
     * 统计课程学习人数
     * @param courseId 课程id
     * @return 学习人数
     */
    public Integer countLearningLessonByCourse(Long courseId) {
        //统计课程学习人数就不需要获取当前登录用户id了，因为统计的课程学习人数不需要区分用户
        //SELECT COUNT( * ) FROM learning_lesson WHERE (course_id = ? AND status IN (?,?,?))
        return lambdaQuery()
                .eq(LearningLesson::getCourseId, courseId)
                .in(LearningLesson::getStatus,  //把未学习、学习中、已学完的状态都算上
                        LessonStatus.NOT_BEGIN.getValue(),
                        LessonStatus.LEARNING.getValue(),
                        LessonStatus.FINISHED.getValue())
                .count();
    }

    /**
     * 创建学习计划
     * @param dto 学习计划表单实体(课程表id、每周学习频率)
     */
    public void createLearningPlan(LearningPlanDTO dto) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询当前用户的课表learning_lesson    条件:user_id  course_id
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, dto.getCourseId())
                .one();//联合唯一索引，最多只能查出一条数据
        if (lesson == null) {
            throw new BizIllegalException("该课程没有加入课表");
        }

        //3.更新课表
//        lesson.setWeekFreq(dto.getFreq());  普通写法
//        lesson.setPlanStatus(PlanStatus.PLAN_RUNNING.getValue());
//        updateById(lesson);  这种方式是整个表的字段更新，只不过是只有一个字段的值变化了
        lambdaUpdate()  //链式编程写法
                .set(LearningLesson::getWeekFreq, dto.getFreq())  //只更新一个字段，效率更高
                .set(LearningLesson::getPlanStatus, PlanStatus.PLAN_RUNNING.getValue())  //更新学习计划状态
                .eq(LearningLesson::getId, lesson.getId())  //根据主键更新
                .update();
    }

    /**
     * 查询我的学习计划
     * @param query 分页参数
     * @return 学习计划分页统计结果
     */
    public LearningPlanPageVO queryMyPlans(PageQuery query) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.TODO 查询本周学习积分

        //3.查询本周总的计划学习小节数量
        //表：learning_lesson  查询条件：userId、status in(0,1)、plan_status=1  查询结果：sum(week_freq)
        //sql：SELECT SUM(week_freq) FROM learning_lesson WHERE (user_id = ? AND status IN (0,1) AND plan_status = 1)
        //在线文档是将sql语句写在xml文件中，然后通过mapper.xml文件引用，我们这里还是用MybatisPlus的方式
        QueryWrapper<LearningLesson> wrapper = new QueryWrapper<>();
        wrapper.select("SUM(week_freq) as weekTotalPlansNum");  //聚合查询sum(week_freq)并起别名
        wrapper.eq("user_id", userId);
        wrapper.in("status", LessonStatus.NOT_BEGIN.getValue(), LessonStatus.LEARNING.getValue());
        wrapper.eq("plan_status", PlanStatus.PLAN_RUNNING.getValue());
        Map<String, Object> map = getMap(wrapper);  //{weekTotalPlansNum=7}，key为别名，value为sum(week_freq)值
        Integer weekTotalPlansNum = 0;
        if (map != null && map.get("weekTotalPlansNum") != null) {  //健壮性判断，避免空指针异常
            weekTotalPlansNum = Integer.valueOf(map.get("weekTotalPlansNum").toString());  //类型转换
        }

        //4.查询本周总的已学习小节数量
        //表：learning_record  查询条件：userId、finish_time得在本周、finished为true  查询结果：count(*)
        //sql：SELECT COUNT(*) FROM learning_record
        //     WHERE user_id = ?
        //     AND finish_time BETWEEN ? AND ?
        //     AND finished = 1
        LocalDate now = LocalDate.now();
        LocalDateTime weekBeginTime = DateUtils.getWeekBeginTime(now);  //本周开始时间
        LocalDateTime weekEndTime = DateUtils.getWeekEndTime(now);      //本周结束时间
        Integer weekFinishedPlansNum = recordMapper.selectCount(Wrappers.<LearningRecord>lambdaQuery()
                .eq(LearningRecord::getUserId, userId)
                .between(LearningRecord::getFinishTime, weekBeginTime, weekEndTime)
                .eq(LearningRecord::getFinished, true));

        //5.查询课表数据
        //表：learning_lesson  查询条件：userId、status in(0,1)、plan_status=1、分页参数
        Page<LearningLesson> page = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .in(LearningLesson::getStatus, LessonStatus.NOT_BEGIN.getValue(), LessonStatus.LEARNING.getValue())
                .eq(LearningLesson::getStatus, PlanStatus.PLAN_RUNNING.getValue())
                .page(query.toMpPage("latest_learn_time", false));  //构建Page对象，并设置排序规则
        List<LearningLesson> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            LearningPlanPageVO vo = new LearningPlanPageVO();
            vo.setTotal(0L);
            vo.setPages(0L);
            vo.setList(CollUtils.emptyList());
            return vo;  //返回空的vo对象
        }

        //6.远程调用课程服务查询课程信息
        //表：course  查询条件：courseIds
        Set<Long> courseIds = records.stream().map(LearningLesson::getCourseId).collect(Collectors.toSet());
        List<CourseSimpleInfoDTO> cinfos = courseClient.getSimpleInfoList(courseIds);
        if (CollUtils.isEmpty(cinfos)) {
            throw new BizIllegalException("课程信息不存在");
        }
        //将cinfos由List结构转换为Map，<课程id, CourseSimpleInfoDTO>
        Map<Long, CourseSimpleInfoDTO> cinfosMap = cinfos.stream()
                .collect(Collectors.toMap(CourseSimpleInfoDTO::getId, c -> c));

        //7.查询学习记录表，本周 当前用户下 每一门课下 已学习的小节数量
        //表：learning_record  聚合查询
        //sql：SELECT lesson_id, COUNT(*) FROM learning_record
        //     WHERE user_id = ?
        //     AND finished = 1
        //     AND finish_time BETWEEN ? AND ?
        //     GROUP BY lesson_id
        QueryWrapper<LearningRecord> rWrapper = new QueryWrapper<>();
        rWrapper.select("lesson_id as lessonId", "COUNT(*) as userId");  //用userId临时存储一下count的结果
        rWrapper.eq("user_id", userId);
        rWrapper.eq("finished", true);
        rWrapper.between("finish_time", weekBeginTime, weekEndTime);
        rWrapper.groupBy("lesson_id");
        List<LearningRecord> learningRecords = recordMapper.selectList(rWrapper);
        //Map中的key是lessonId，value是当前用户对该课程下已学习的小节数量(此时userId不代表用户id)
        Map<Long, Long> courseWeekFinishNum = learningRecords.stream()
                .collect(Collectors.toMap(LearningRecord::getLessonId, c -> c.getUserId()));

        //8.封装vo返回
        LearningPlanPageVO vo = new LearningPlanPageVO();
        vo.setWeekTotalPlan(weekTotalPlansNum);    //本周总的计划学习小节数量
        vo.setWeekFinished(weekFinishedPlansNum);  //本周总的已学习小节数量

        List<LearningPlanVO> voList = new ArrayList<>();
        for (LearningLesson record : records) {
            LearningPlanVO planVO = BeanUtils.copyBean(record, LearningPlanVO.class);
            CourseSimpleInfoDTO infoDTO = cinfosMap.get(record.getCourseId());
            if (infoDTO != null) {
                planVO.setCourseName(infoDTO.getName());  //课程名称
                planVO.setSections(infoDTO.getSectionNum());    //课程小节数
            }
//            Long aLong = courseWeekFinishNum.get(record.getId());
//            if (aLong != null) {
//                planVO.setWeekLearnedSections(aLong.intValue());  //本周已学习小节数
//            }else {
//                planVO.setWeekLearnedSections(0);
//            }
            //下面这行代码和上面注释掉的一段代码是一样的，但是更加简洁
            planVO.setWeekLearnedSections(courseWeekFinishNum.getOrDefault(record.getId(), 0L).intValue());
            voList.add(planVO);
        }

//        vo.setList(voList);  手动赋值
//        vo.setTotal(page.getTotal());
//        vo.setPages(page.getPages());
//        return vo;
        return vo.pageInfo(page.getTotal(), page.getPages(), voList);  //pageInfo内部其实就是手动赋值
    }
}

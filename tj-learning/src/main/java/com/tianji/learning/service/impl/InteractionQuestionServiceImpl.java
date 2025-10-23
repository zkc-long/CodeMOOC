package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.cache.CategoryCache;
import com.tianji.api.client.course.CatalogueClient;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.client.search.SearchClient;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.course.CataSimpleInfoDTO;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.domain.vo.QuestionVO;
import com.tianji.learning.enums.QuestionStatus;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.service.IInteractionQuestionService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.service.IInteractionReplyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 互动提问的问题表 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-22
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InteractionQuestionServiceImpl extends ServiceImpl<InteractionQuestionMapper, InteractionQuestion> implements IInteractionQuestionService {

    private final IInteractionReplyService replyService;
    private final UserClient userClient;
    private final SearchClient searchClient;
    private final CourseClient courseClient;
    private final CatalogueClient catalogueClient;
    private final CategoryCache categoryCache;

    /**
     * 新增互动问题
     * @param dto 互动问题表单信息
     */
    public void saveQuestion(QuestionFormDTO dto) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.将dto转换为po
        InteractionQuestion question = BeanUtils.toBean(dto, InteractionQuestion.class);

        //3.补充数据
        question.setUserId(userId);

        //4.保存互动问题数据
        save(question);
    }

    /**
     * 修改互动问题
     * @param id 互动问题id
     * @param dto 互动问题表单信息
     */
    public void updateQuestion(Long id, QuestionFormDTO dto) {
        //1.校验
        //1.1.手动检验部分属性
        if (StringUtils.isBlank(dto.getTitle()) ||  //标题、互动问题描述、是否匿名提问
                StringUtils.isBlank(dto.getDescription()) || dto.getAnonymity() == null) {
            throw new BadRequestException("非法参数");
        }
        //1.2.校验id
        InteractionQuestion question = getById(id);
        if (question == null) {
            throw new BadRequestException("非法参数");
        }
        //1.3.校验用户(只能修改自己的互动问题)
        Long userId = UserContext.getUser();
        if (!userId.equals(question.getUserId())) {  //Long类型不能用==比较
            throw new BadRequestException("不能修改别人的互动问题");
        }

        //2.将dto转换为po
        question.setTitle(dto.getTitle());
        question.setDescription(dto.getDescription());
        question.setAnonymity(dto.getAnonymity());

        //3.修改互动问题数据
        updateById(question);
    }

    /**
     * 分页查询互动问题-用户端
     * @param query 互动问题分页查询条件
     * @return 互动问题列表
     */
    public PageDTO<QuestionVO> queryQuestionPage(QuestionPageQuery query) {
        //1.校验，参数courseId
        if (query.getCourseId() == null) {  //前端courseId是必传的，sectionId可传可不传
            throw new BadRequestException("课程id不能为空");
        }

        //2.获取当前登录用户id
        Long userId = UserContext.getUser();

        //3.分页查询互动问题数据
        //表：interaction_question
        //条件：courseId、onlyMine为true才会加userId、小节id不为空才加、hidden为false、分页查询、按提问时间倒序
        Page<InteractionQuestion> page = lambdaQuery()
                //MybatisPlus在查询时，如何排除个别字段不查询
                //第一种写法：最简单，要查什么就列什么，但是查多字段要写好多方法引用
                //.select(InteractionQuestion::getId, InteractionQuestion::getTitle, InteractionQuestion::getCourseId)

                //第二种写法：可以排除某些字段
//                .select(InteractionQuestion.class, new Predicate<TableFieldInfo>() {
//                    @Override
//                    public boolean test(TableFieldInfo tableFieldInfo) {
//                        //tableFieldInfo.getProperty()  获取InteractionQuestion实体类的属性名称
//                        return !tableFieldInfo.getProperty().equals("description");  //指定不查询的字段
//                    }
//                })
                .select(InteractionQuestion.class,
                        tableFieldInfo -> !tableFieldInfo.getProperty().equals("description"))

                .eq(InteractionQuestion::getCourseId, query.getCourseId())
                .eq(query.getOnlyMine(), InteractionQuestion::getUserId, userId)
                .eq(query.getSectionId() != null, InteractionQuestion::getSectionId, query.getSectionId())
                .eq(InteractionQuestion::getHidden, false)  //前端不会传的隐藏条件
                //.page(query.toMpPage("create_time", false))
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> records = page.getRecords();  //当前查询到的结果集
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }

        Set<Long> latestAnswerIds = new HashSet<>();  //互动问题的最新回答的id集合
        Set<Long> userIds = new HashSet<>();  //互动问题的用户id集合(非匿名的提问者id + 非匿名的最新回答用户id)
        for (InteractionQuestion record : records) {
            if (!record.getAnonymity()) {  //提问者如果是匿名的，则不需要查询用户信息，也就不需要将用户id加入集合中
                userIds.add(record.getUserId());
            }
            if (record.getLatestAnswerId() != null) {  //不是每一个问题都有最新的回答，刚发的问题可能没有回答
                latestAnswerIds.add(record.getLatestAnswerId());
            }
        }
        /*Set<Long> latestAnswerIds = records.stream()
                .filter(c -> c.getLatestAnswerId() != null)
                .map(InteractionQuestion::getLatestAnswerId)
                .collect(Collectors.toSet());*/

        //4.根据最新回答id，查询最新回答信息
        //表：interaction_reply，条件：in latestAnswerIds、hidden为false
        Map<Long, InteractionReply> replyMap = new HashMap<>();
        if (CollUtils.isNotEmpty(latestAnswerIds)) {  //最新回答id集合有可能为空，需要做非空校验
            //List<InteractionReply> replyList = replyService.listByIds(latestAnswerIds);
            List<InteractionReply> replyList = replyService.list(Wrappers.<InteractionReply>lambdaQuery()
                    .in(InteractionReply::getId, latestAnswerIds)
                    .eq(InteractionReply::getHidden, false));
            for (InteractionReply reply : replyList) {
                if (!reply.getAnonymity()) {
                    userIds.add(reply.getUserId());  //将最新回答的用户id存入userIds中
                }
                replyMap.put(reply.getId(), reply);
            }
//            Map<Long, InteractionReply> replyMap1 = replyList
//                    .stream().collect(Collectors.toMap(InteractionReply::getId, c -> c));
        }

        //5.远程调用用户服务，批量获取用户信息
        List<UserDTO> userDTOS = userClient.queryUserByIds(userIds);
        Map<Long, UserDTO> userDTOMap = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, c -> c));

        //6.封装vo返回
        List<QuestionVO> voList = new ArrayList<>();
        for (InteractionQuestion record : records) {
            QuestionVO vo = BeanUtils.toBean(record, QuestionVO.class);
            if (!vo.getAnonymity()) {  //提问者如果是非匿名，才设置提问者昵称和头像
                UserDTO userDTO = userDTOMap.get(record.getUserId());
                if (userDTO != null) {
                    vo.setUserName(userDTO.getName());  //提问者昵称
                    vo.setUserIcon(userDTO.getIcon());  //提问者头像
                }
            }
            InteractionReply reply = replyMap.get(record.getLatestAnswerId());
            if (reply != null) {
                if (!reply.getAnonymity()) {  //最新回答如果是非匿名，才设置最新回答者的昵称
                    UserDTO userDTO = userDTOMap.get(reply.getUserId());
                    if (userDTO != null) {
                        vo.setLatestReplyUser(userDTO.getName());  //最新的回答者昵称
                    }
                }
                vo.setLatestReplyContent(reply.getContent());  //最新的回答信息
            }
            voList.add(vo);
        }

        return PageDTO.of(page, voList);
    }

    /**
     * 根据id查询问题详情-用户端
     * @param id 问题id
     * @return 问题详情
     */
    public QuestionVO queryQuestById(Long id) {
        //1.校验
        if (id == null) {
            throw new BadRequestException("非法参数");
        }

        //2.查询互动问题表，按主键查询
        InteractionQuestion question = this.getById(id);
        if (question == null) {
            throw new BadRequestException("问题不存在");
        }

        //3.如果该问题管理员设置了隐藏，则返回null
        if (question.getHidden()) {
            return null;
        }

        //4.封装vo返回
        QuestionVO questionVO = BeanUtils.copyBean(question, QuestionVO.class);

        //5.如果用户是匿名提问，不用查询用户昵称和头像
        if (!question.getAnonymity()) {  //非匿名
            //调用用户服务，查询用户昵称和头像
            UserDTO userDTO = userClient.queryUserById(question.getUserId());
            if (userDTO != null) {
                questionVO.setUserName(userDTO.getName());
                questionVO.setUserIcon(userDTO.getIcon());
            }
        }
        return questionVO;
    }

    /**
     * 根据id删除当前用户问题
     * @param id 问题id
     */
    @Transactional  //保证事务一致性
    public void deleteQuestionById(Long id) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询问题是否存在
        InteractionQuestion question = this.getById(id);
        if (question == null) {
            throw new BadRequestException("要删除的问题不存在");
        }

        //3.判断是否是当前用户提问的
        if (!question.getUserId().equals(userId)) {  //Long类型不能用==比较
            //4.如果不是则报错
            throw new BadRequestException("不能删除别人的问题");
        }

        //5.如果是则删除问题
        //表：interaction_question，条件：id(主键)
        //removeById是MybatisPlus提供的方法，专门根据主键字段进行删除
        this.removeById(id);

        //6.然后删除问题下的回答及评论
        //表：interaction_reply，条件：questionId(外键)
        //master分支调用的是replyMapper.delete，我这里调用的是replyService.remove
        //由于是根据外键questionId进行删除，所以不能用removeById，构建查询条件可以new QueryWrapper或者是用Wrappers
        replyService.remove(Wrappers.<InteractionReply>lambdaQuery().eq(InteractionReply::getQuestionId, id));
    }

    /**
     * 分页查询问题列表-管理端
     * @param query 互动问题管理端分页查询条件
     * @return 互动问题列表
     */
    public PageDTO<QuestionAdminVO> queryQuestionPageAdmin(QuestionAdminPageQuery query) {
        //0.如果用户传了课程的名称参数，则从es中获取该名称对应的课程id
        String courseName = query.getCourseName();
        List<Long> cids = null;
        if (StringUtils.isNotBlank(courseName)) {  //如果传了课程名称参数
            cids = searchClient.queryCoursesIdByName(courseName);  //feign远程调用搜索服务，从es中搜索关键字对应课程id
            if (CollUtils.isEmpty(cids)) {  //如果没有从es中搜索到数据
                return PageDTO.empty(0L, 0L);
            }
        }

        //1.查询互动问题表
        //表：interaction_question，条件：前端传了就加上、分页、排序按提问时间倒序
        Page<InteractionQuestion> page = this.lambdaQuery()
                .in(CollUtils.isNotEmpty(cids), InteractionQuestion::getCourseId, cids)
                .eq(query.getStatus() != null, InteractionQuestion::getStatus, query.getStatus())
                .between(query.getBeginTime() != null && query.getEndTime() != null,
                        InteractionQuestion::getCreateTime, query.getBeginTime(), query.getEndTime())
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(0L, 0L);
        }

        Set<Long> uids = new HashSet<>();  //用户id集合
        Set<Long> courseIds = new HashSet<>();  //课程id集合
        Set<Long> chapterAndSectionIds = new HashSet<>();  //章和节id集合
        for (InteractionQuestion record : records) {
            uids.add(record.getUserId());
            courseIds.add(record.getCourseId());
            chapterAndSectionIds.add(record.getChapterId());  //章id
            chapterAndSectionIds.add(record.getSectionId());  //节id
        }
        //2.远程调用用户服务，获取用户信息
        List<UserDTO> userDTOS = userClient.queryUserByIds(uids);
        if (CollUtils.isEmpty(userDTOS)) {
            throw new BizIllegalException("用户不存在");
        }
        Map<Long, UserDTO> userDTOMap = userDTOS.stream()
                .collect(Collectors.toMap(UserDTO::getId, c -> c));

        //3.远程调用课程服务，获取课程信息
        List<CourseSimpleInfoDTO> cinfos = courseClient.getSimpleInfoList(courseIds);
        if (CollUtils.isEmpty(cinfos)) {
            throw new BizIllegalException("课程不存在");
        }
        Map<Long, CourseSimpleInfoDTO> cinfoMap = cinfos.stream()
                .collect(Collectors.toMap(CourseSimpleInfoDTO::getId, c -> c));

        //4.远程调用课程服务，获取章节信息
        List<CataSimpleInfoDTO> cataSimpleInfoDTOS = catalogueClient.batchQueryCatalogue(chapterAndSectionIds);
        if (CollUtils.isEmpty(cataSimpleInfoDTOS)) {
            throw new BizIllegalException("章节信息不存在");
        }
        Map<Long, String> cataInfoDTOMap = cataSimpleInfoDTOS.stream()
                .collect(Collectors.toMap(CataSimpleInfoDTO::getId, c -> c.getName()));

        //6.po转vo
        List<QuestionAdminVO> voList = new ArrayList<>();
        for (InteractionQuestion record : records) {
            QuestionAdminVO adminVO = BeanUtils.copyBean(record, QuestionAdminVO.class);
            UserDTO userDTO = userDTOMap.get(record.getUserId());
            if (userDTO != null) {
                adminVO.setUserName(userDTO.getName());
            }
            CourseSimpleInfoDTO cinfoDTO = cinfoMap.get(record.getCourseId());
            if (cinfoDTO != null) {
                adminVO.setCourseName(cinfoDTO.getName());
                List<Long> categoryIds = cinfoDTO.getCategoryIds();  //一二三级分类id集合
                //5.获取课程一二三级分类id
                String categoryNames = categoryCache.getCategoryNames(categoryIds);
                adminVO.setCategoryName(categoryNames);  //三级分类名称，拼接字段
            }
            adminVO.setChapterName(cataInfoDTOMap.get(record.getChapterId()));  //章名称
            adminVO.setSectionName(cataInfoDTOMap.get(record.getSectionId()));  //节名称

            voList.add(adminVO);
        }

        return PageDTO.of(page, voList);
    }

    /**
     * 隐藏或显示问题-管理端
     * @param id 问题id
     * @param hidden 是否隐藏
     */
    public void hiddenQuestionAdmin(Long id, Boolean hidden) {
        InteractionQuestion question = this.getById(id);
        if (question == null) {
            throw new BadRequestException("要隐藏或显示的问题不存在");
        }
        question.setHidden(hidden);
        this.updateById(question);
    }

    /**
     * 根据id查询问题详情-管理端
     * @param id 问题id
     * @return 问题详情
     */
    public QuestionAdminVO queryQuestionAdminVOById(Long id) {
        //1.校验
        if (id == null) {
            throw new BadRequestException("非法参数");
        }

        //2.查询互动问题表
        //表：interaction_question，条件：id(主键)
        InteractionQuestion question = this.getById(id);
        if (question == null) {
            throw new BadRequestException("根据id查询的问题不存在");
        }

        //3.转po为vo
        QuestionAdminVO vo = BeanUtils.copyBean(question, QuestionAdminVO.class);

        //4.远程调用用户服务，获取用户信息
        UserDTO userDTO = userClient.queryUserById(question.getUserId());
        if (userDTO != null) {
            vo.setUserName(userDTO.getName());  //用户名称
            vo.setUserIcon(userDTO.getIcon());  //用户头像
        }

        //5.远程调用课程服务，获取课程信息
        CourseFullInfoDTO cinfo = courseClient
                .getCourseInfoById(question.getCourseId(), false, true);
        if (cinfo != null) {
            vo.setCourseName(cinfo.getName());  //课程名称
            vo.setCategoryName(categoryCache.getCategoryNames(cinfo.getCategoryIds()));  //三级分类名称，拼接字段
            List<Long> teacherIds = cinfo.getTeacherIds();
            if (CollUtils.isEmpty(teacherIds)) {
                throw new BizIllegalException("教师不存在");
            }
            List<UserDTO> teachers = userClient.queryUserByIds(teacherIds);
            if(CollUtils.isNotEmpty(teachers)) {
                vo.setTeacherName(teachers.stream()  //教师名称
                        .map(UserDTO::getName).collect(Collectors.joining("/")));
            }
        }

        //6.远程调用课程服务，获取章节信息
        Set<Long> chapterAndSectionIds = new HashSet<>(); //章和节id集合
        chapterAndSectionIds.add(question.getChapterId());
        chapterAndSectionIds.add(question.getSectionId());
        List<CataSimpleInfoDTO> cataSimpleInfoDTOS = catalogueClient.batchQueryCatalogue(chapterAndSectionIds);
        if (CollUtils.isEmpty(cataSimpleInfoDTOS)) {
            throw new BizIllegalException("章节信息不存在");
        }
        Map<Long, String> cataInfoDTOMap = cataSimpleInfoDTOS.stream()
                .collect(Collectors.toMap(CataSimpleInfoDTO::getId, c -> c.getName()));
        vo.setChapterName(cataInfoDTOMap.get(question.getChapterId()));  //章名称
        vo.setSectionName(cataInfoDTOMap.get(question.getSectionId()));  //节名称

        //7.已查看该问题，修改status为已查看
        question.setStatus(QuestionStatus.CHECKED);
        this.updateById(question);

        //8.返回vo
        return vo;
    }
}

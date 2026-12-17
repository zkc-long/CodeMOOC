package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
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
import com.tianji.common.utils.*;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.domain.vo.QuestionVO;
import com.tianji.learning.enums.QuestionStatus;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.service.InteractionQuestionService;
import com.tianji.learning.service.IInteractionReplyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
* @author hunji
* @description 针对表【interaction_question(互动提问的问题表)】的数据库操作Service实现
* @createDate 2026-11-17 16:51:44
*/
@Service
@RequiredArgsConstructor
public class InteractionQuestionServiceImpl extends ServiceImpl<InteractionQuestionMapper, InteractionQuestion>
    implements InteractionQuestionService {

    private final IInteractionReplyService replyService;

    private final UserClient userClient;

    private final CourseClient courseClient;
//    搜索服务客户端
    private final SearchClient searchClient;
//    章节信息客户端
    private final CatalogueClient catalogueClient;
//    课程分类工具类
    private final CategoryCache categoryCache;


    @Override
    public void saveQuestion(QuestionFormDTO dto) {
//        获取登录用户
        Long user = UserContext.getUser();
//        数据封装
        InteractionQuestion question = new InteractionQuestion();
        BeanUtils.copyProperties(dto, question);
        question.setUserId(user);
//        写入数据库
        this.save(question);
    }

    @Override
    public PageDTO<QuestionVO> pageQueryQuestion(QuestionPageQuery query) {
        Long courseId = query.getCourseId();
        Long sectionId = query.getSectionId();
        if(null == courseId && null == sectionId){
            throw new BadRequestException("课程ID和小节ID不能都为空");
        }
//        分页查询
        Page<InteractionQuestion> page = lambdaQuery()
                // 分页查询排除字段的方法, description字段用于存储问题描述
                .select(InteractionQuestion.class, info -> !info.getProperty().equals("description"))
                .eq(null != query.getOnlyMine(), InteractionQuestion::getUserId, UserContext.getUser())
                .eq(courseId != null, InteractionQuestion::getCourseId, courseId)
                .eq(sectionId != null, InteractionQuestion::getSectionId, sectionId)
                .eq(InteractionQuestion::getHidden, false)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> list = page.getRecords();
        if(CollUtils.isEmpty(list)){
            return PageDTO.empty(page);
        }
//        查询剩余字段信息
        Set<Long> userIds = new HashSet<>();
        Set<Long> answerIds = new HashSet<>();
        for(InteractionQuestion q : list){
            if(!q.getAnonymity()){
                userIds.add(q.getUserId());
            }
            answerIds.add(q.getLatestAnswerId());
        }
//        根据id查询最近一次回答
        answerIds.remove(null);
        Map<Long, InteractionReply> replyMap = new HashMap<>(answerIds.size());
        if(CollUtils.isNotEmpty(answerIds)){
            List<InteractionReply> interactionReplies = replyService.listByIds(answerIds);
            for(InteractionReply reply : interactionReplies){
                replyMap.put(reply.getId(), reply);
                if(!reply.getAnonymity()){
//                    添加回答者的id
                    userIds.add(reply.getUserId());
                }
            }
        }
//        根据用户id查询信息
        userIds.remove(null);
        Map<Long, UserDTO> userMap = new HashMap<>(userIds.size());
        if(CollUtils.isNotEmpty(userIds)){
            List<UserDTO> users = userClient.queryUserByIds(userIds);
             userMap = users.stream()
                    .collect(Collectors.toMap(UserDTO::getId, u -> u));
        }
//        封装VO
        List<QuestionVO> voList = new ArrayList<>(list.size());
        for (InteractionQuestion question : list) {
            QuestionVO questionVO = BeanUtils.copyProperties(question, QuestionVO.class);
            voList.add(questionVO);
//            提问者信息
            UserDTO userDTO = userMap.get(question.getUserId());
            if(null != userDTO){
                questionVO.setUserName(userDTO.getUsername());
                questionVO.setUserId(userDTO.getId());
                questionVO.setUserIcon(userDTO.getIcon());
            }
//            最后一次的回答者信息
            InteractionReply reply = replyMap.get(question.getLatestAnswerId());
            if(null != reply){
                questionVO.setLatestReplyContent(reply.getContent());
                if(!reply.getAnonymity()){
                    UserDTO DTO = userMap.get(reply.getUserId());
                    if(DTO != null){
                        questionVO.setLatestReplyUser(DTO.getUsername());
                    }
                }
            }
        }
        return PageDTO.of(page, voList);
    }

    @Override
    public QuestionVO queryQuestionById(Long id) {
        InteractionQuestion question = getById(id);
//        数据不存在或者消息被隐藏
        if(null == question || question.getHidden()){
            return null;
        }
//        非匿名
        UserDTO user = null;
        if(!question.getAnonymity()){
             user = userClient.queryUserById(question.getUserId());
        }
        QuestionVO questionVO = BeanUtils.copyProperties(question, QuestionVO.class);
        if(null != user){
            questionVO.setUserName(user.getUsername());
            questionVO.setUserIcon(user.getIcon());
        }
        return questionVO;
    }

    @Override
    public PageDTO<QuestionAdminVO> queryQuestionPageAdmin(QuestionAdminPageQuery query) {
//        处理课程名称
        List<Long> courseIds = null;
        if(StringUtils.isNotBlank(query.getCourseName())){
            courseIds =  searchClient.queryCoursesIdByName(query.getCourseName());
            if(CollUtils.isEmpty(courseIds)){
                return PageDTO.empty(0L, 0L);
            }
        }
//        分页查询
        Integer status = query.getStatus();
        LocalDateTime begin = query.getBeginTime();
        LocalDateTime end = query.getEndTime();
        Page<InteractionQuestion> page = lambdaQuery()
                .in(courseIds != null, InteractionQuestion::getCourseId, courseIds)
                .eq(status != null, InteractionQuestion::getStatus, status)
                .gt(begin != null, InteractionQuestion::getCreateTime, begin)
                .lt(end != null, InteractionQuestion::getCreateTime, end)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> list = page.getRecords();
        if(CollUtils.isEmpty(list)){
            return PageDTO.empty(page);
        }
//        获取各种数据的id集合
        Set<Long> userIds = new HashSet<>();
        Set<Long> cIds = new HashSet<>();
        Set<Long> cateIds = new HashSet<>();
        for (InteractionQuestion q : list) {
            userIds.add(q.getUserId());
            cIds.add(q.getCourseId());
            cateIds.add(q.getChapterId());
            cateIds.add(q.getSectionId());
        }
        userIds.remove(null);
        cIds.remove(null);
        cateIds.remove(null);
        List<UserDTO> userDTOS = userClient.queryUserByIds(userIds);
        Map<Long, UserDTO> userMap = new HashMap<>(userDTOS.size());
        if(CollUtils.isNotEmpty(userDTOS)){
            userMap = userDTOS.stream()
                    .collect(Collectors.toMap(UserDTO::getId, u -> u));
        }
        List<CourseSimpleInfoDTO> cInfos = courseClient.getSimpleInfoList(cIds);
        Map<Long, CourseSimpleInfoDTO> cInfoMap = new HashMap<>(cInfos.size());
        if(CollUtils.isNotEmpty(userDTOS)){
            cInfoMap = cInfos.stream()
                    .collect(Collectors.toMap(CourseSimpleInfoDTO::getId, u -> u));
        }
        List<CataSimpleInfoDTO> cataInfos = catalogueClient.batchQueryCatalogue(cateIds);
        Map<Long, String> cataInfoMap = new HashMap<>(cataInfos.size());
        if(CollUtils.isNotEmpty(userDTOS)){
            cataInfoMap = cataInfos.stream()
                    .collect(Collectors.toMap(CataSimpleInfoDTO::getId, CataSimpleInfoDTO::getName));
        }
//        封装数据
        List<QuestionAdminVO> voList = new ArrayList<>(list.size());
        for (InteractionQuestion q : list) {
//            po转vo, 属性拷贝
            QuestionAdminVO vo = BeanUtils.copyProperties(q, QuestionAdminVO.class);
            voList.add(vo);
//            用户信息
            UserDTO userDTO = userMap.get(q.getUserId());
            if(null != userDTO){
                vo.setUserName(userDTO.getUsername());
            }
//            课程信息
            CourseSimpleInfoDTO cInfo = cInfoMap.get(q.getCourseId());
            if(null != cInfo){
                vo.setCourseName(cInfo.getName());
//                使用工具类获取缓存的分类信息
                vo.setCategoryName(categoryCache.getCategoryNames(cInfo.getCategoryIds()));
            }
//            章节信息
            vo.setChapterName(cataInfoMap.getOrDefault(q.getChapterId(), ""));
            vo.setSectionName(cataInfoMap.getOrDefault(q.getSectionId(), ""));
        }
        return PageDTO.of(page, voList);
    }

    @Override
    public QuestionAdminVO queryQuestionByIdAdmin(Long id) {
        AssertUtils.isNotNull(id, "非法参数");
        InteractionQuestion one = this.lambdaQuery()
                .eq(InteractionQuestion::getId, id)
                .one();
        ArrayList<Long> uIds = new ArrayList<>();
        ArrayList<Long> cIds = new ArrayList<>();
        uIds.add(one.getUserId());
        cIds.add(one.getChapterId());
        cIds.add(one.getSectionId());
//        查询课程信息
        CourseFullInfoDTO cInfo = courseClient
                .getCourseInfoById(one.getCourseId(), false, true);
        if(null == cInfo){
            throw new BizIllegalException("该问题课程不存在!");
        }
        List<CataSimpleInfoDTO> catas = catalogueClient.batchQueryCatalogue(cIds);
        if(CollUtils.isEmpty(catas)){
            throw new BizIllegalException("章节信息不存在!");
        }
        Map<Long, String> cataInfoMap = catas.stream()
                .collect(Collectors.toMap(CataSimpleInfoDTO::getId, CataSimpleInfoDTO::getName));
        uIds.addAll(cInfo.getTeacherIds()); // 管理端需查询教师信息
        List<UserDTO> userDTOS = userClient.queryUserByIds(uIds);
        if(CollUtils.isEmpty(userDTOS)){
            throw new BizIllegalException("用户集合不存在!");
        }
        Map<Long, UserDTO> userMap = userDTOS.stream()
                .collect(Collectors.toMap(UserDTO::getId, u -> u));
        QuestionAdminVO vo = BeanUtils.copyProperties(one, QuestionAdminVO.class);
        vo.setCourseName(cInfo.getName());
        UserDTO userDTO = userMap.get(one.getUserId());
        if(userDTO != null){
            vo.setUserName(userDTO.getUsername());
            vo.setUserIcon(userDTO.getIcon());
            vo.setTeacherName(userMap.get(cInfo.getTeacherIds().get(0)).getName());
        }
        vo.setSectionName(cataInfoMap.getOrDefault(one.getSectionId(), ""));
        vo.setChapterName(cataInfoMap.getOrDefault(one.getChapterId(), ""));
        List<Long> cateIds = cInfo.getCategoryIds();
        String cate = categoryCache.getCategoryNames(cateIds);
        vo.setCategoryName(cate);
        Integer answerTimes = replyService.lambdaQuery()
                .eq(InteractionReply::getQuestionId, id)
                .eq(InteractionReply::getAnswerId,0L)
                .count();
        vo.setAnswerTimes(answerTimes);
        boolean update = lambdaUpdate()
                .eq(InteractionQuestion::getId, id)
                .set(InteractionQuestion::getStatus, QuestionStatus.CHECKED)
                .update();
        if(!update){
            throw new BizIllegalException("更新问题状态失败!");
        }
        return vo;
    }

    @Override
    public void setQuestionHidden(Long id, Boolean hidden) {
        lambdaUpdate().eq(InteractionQuestion::getId, id).set(InteractionQuestion::getHidden, hidden).update();
    }
}





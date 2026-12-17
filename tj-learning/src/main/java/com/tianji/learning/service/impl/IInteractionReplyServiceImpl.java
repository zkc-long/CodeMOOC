package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.api.client.remark.RemarkClient;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.DbException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.ReplyDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;
import com.tianji.learning.enums.QuestionStatus;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.service.IInteractionReplyService;
import com.tianji.learning.mapper.InteractionReplyMapper;
import com.tianji.learning.service.InteractionQuestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.tianji.common.constants.Constant.*;

/**
* @author hunji
* @description 针对表【interaction_reply(互动问题的回答或评论)】的数据库操作Service实现
* @createDate 2026-11-17 17:06:40
*/
@Service
@RequiredArgsConstructor
public class IInteractionReplyServiceImpl extends ServiceImpl<InteractionReplyMapper, InteractionReply>
    implements IInteractionReplyService {

    private final InteractionQuestionMapper questionMapper;
    private final UserClient userClient;
    private final RemarkClient remarkClient;

    @Override
    public void addReplyOrAnswer(ReplyDTO dto) {
        Long user = UserContext.getUser();
        InteractionReply reply = BeanUtils.copyBean(dto, InteractionReply.class);
        reply.setUserId(user);
        boolean save = save(reply);
        InteractionQuestion question = questionMapper.selectById(dto.getQuestionId());
        if(!save) throw new DbException("新增评论或回答失败");
//        为问题的回答
        if(dto.getAnswerId() == null && dto.getTargetReplyId() == null) {
            question.setAnswerTimes(question.getAnswerTimes() + 1);
            question.setLatestAnswerId(reply.getId());
        }else{
//         为评论
//            为回复的评论数量加1
            InteractionReply byId = getById(dto.getAnswerId());
            byId.setReplyTimes(byId.getReplyTimes() + 1);
            updateById(byId);
        }
//        学生回答
        if(dto.getIsStudent()){
            question.setStatus(QuestionStatus.UN_CHECK);
        }
        questionMapper.updateById(question);
    }

    @Override
    public PageDTO<ReplyVO> queryReplyOrAnswerPage(ReplyPageQuery query, Boolean aFalse) {
        Long questionId = query.getQuestionId();
        Long answerId = query.getAnswerId();
        if(questionId == null && answerId == null) {
            throw new BadRequestException("问题id和回答id不能同时为空!");
        }
//        分页查询评论和回答
        Page<InteractionReply> page = lambdaQuery()
                .eq(questionId != null, InteractionReply::getQuestionId, questionId)
                .eq(InteractionReply::getAnswerId, answerId == null? 0L: answerId)
                .eq(!aFalse, InteractionReply::getHidden, Boolean.FALSE)
                .page(query.toMpPage(new OrderItem(DATA_FIELD_NAME_LIKED_TIME,false),new OrderItem(DATA_FIELD_NAME_CREATE_TIME,false)));
        List<InteractionReply> records = page.getRecords();
        Map<Long, Boolean> isAnonymity = records.stream().collect(Collectors.toMap(InteractionReply::getId, InteractionReply::getAnonymity));
        Set<Long> uIds = new HashSet<>();
        Set<Long> rIds = new HashSet<>();
        for (InteractionReply r : records) {
            uIds.add(r.getUserId());
            if(query.getAnswerId() != null){
                uIds.add(r.getTargetUserId());
            }
            rIds.add(r.getId());
        }
//        查询点赞信息
        Set<Long> likes = remarkClient.getLikesStatusByBizIds(rIds);
//        查询用户信息
        List<UserDTO> userDTOS = userClient.queryUserByIds(uIds);
        Map<Long, UserDTO> collect = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, u -> u));
        List<ReplyVO> replyVOS = new ArrayList<>(records.size());
        for (InteractionReply r : records) {
            ReplyVO replyVO = BeanUtils.copyProperties(r, ReplyVO.class);
            replyVO.setUserId(r.getUserId());
            replyVO.setHidden(r.getHidden());
            replyVO.setAnonymity(r.getAnonymity());
            replyVO.setTargetUserId(r.getTargetUserId());
            replyVO.setUserType(collect.get(r.getUserId()).getType());
            if(!r.getAnonymity() || aFalse){
                replyVO.setUserName(collect.get(r.getUserId()).getName());
                replyVO.setUserIcon(collect.get(r.getUserId()).getIcon());
            }else{
                replyVO.setUserName("匿名用户");
            }
            if(r.getTargetReplyId() == 0){
                replyVO.setTargetUserName(null);
            }else{
                if(!isAnonymity.get(r.getTargetReplyId()) || aFalse){
                    replyVO.setTargetUserName(collect.get(r.getTargetReplyId()).getName());
                }else{
                    replyVO.setTargetUserName("匿名用户");
                }
            }
            replyVO.setLiked(likes.contains(r.getId()));
            replyVOS.add(replyVO);
        }
        return PageDTO.of(page, replyVOS);
    }

    @Override
    public void setQuestionHidden(Long id, Boolean hidden) {
        lambdaUpdate().eq(InteractionReply::getId, id).set(InteractionReply::getHidden, hidden).update();
    }
}





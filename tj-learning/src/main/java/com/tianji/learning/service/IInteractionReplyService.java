package com.tianji.learning.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.ReplyDTO;
import com.tianji.learning.domain.po.InteractionReply;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;

import javax.validation.Valid;

/**
* @author hunji
* @description 针对表【interaction_reply(互动问题的回答或评论)】的数据库操作Service
* @createDate 2026-11-17 17:06:40
*/
public interface IInteractionReplyService extends IService<InteractionReply> {

    void addReplyOrAnswer(@Valid ReplyDTO dto);

    PageDTO<ReplyVO> queryReplyOrAnswerPage(ReplyPageQuery query, Boolean aFalse);

    void setQuestionHidden(Long id, Boolean hidden);
}

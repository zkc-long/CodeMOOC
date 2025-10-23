package com.tianji.learning.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.ReplyDTO;
import com.tianji.learning.domain.po.InteractionReply;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;

/**
 * <p>
 * 互动问题的回答或评论 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-22
 */
public interface IInteractionReplyService extends IService<InteractionReply> {

    /**
     * 新增回答或评论
     * @param dto 互动回答信息
     */
    void saveReply(ReplyDTO dto);

    /**
     * 分页查询回答或评论列表-用户端/管理端
     * @param query 互动回答分页查询条件
     * @param isAdmin 是否是管理端
     * @return 互动回答或评论列表
     */
    PageDTO<ReplyVO> queryReplyPage(ReplyPageQuery query, Boolean isAdmin);

    /**
     * 隐藏或显示回答或评论-管理端
     * @param id 回答或评论id
     * @param hidden 是否隐藏
     */
    void hiddenReplyAdmin(Long id, Boolean hidden);

    /**
     * 根据id查询回答或评论详情-管理端
     * @param id 互动回答或评论id
     * @return 互动回答或评论详情-管理端
     */
    ReplyVO queryReplyVOByIdAdmin(Long id);
}

package com.tianji.learning.service;

import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.domain.vo.QuestionVO;

/**
 * <p>
 * 互动提问的问题表 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-22
 */
public interface IInteractionQuestionService extends IService<InteractionQuestion> {

    /**
     * 新增互动问题
     * @param dto 互动问题表单信息
     */
    void saveQuestion(QuestionFormDTO dto);

    /**
     * 修改互动问题
     * @param id 互动问题id
     * @param dto 互动问题表单信息
     */
    void updateQuestion(Long id, QuestionFormDTO dto);

    /**
     * 分页查询互动问题-用户端
     * @param query 互动问题分页查询条件
     * @return 互动问题列表
     */
    PageDTO<QuestionVO> queryQuestionPage(QuestionPageQuery query);

    /**
     * 根据id查询问题详情-用户端
     * @param id 问题id
     * @return 问题详情
     */
    QuestionVO queryQuestById(Long id);

    /**
     * 根据id删除当前用户问题
     * @param id 问题id
     */
    void deleteQuestionById(Long id);

    /**
     * 分页查询问题列表-管理端
     * @param query 互动问题管理端分页查询条件
     * @return 互动问题列表
     */
    PageDTO<QuestionAdminVO> queryQuestionPageAdmin(QuestionAdminPageQuery query);

    /**
     * 隐藏或显示问题-管理端
     * @param id 问题id
     * @param hidden 是否隐藏
     */
    void hiddenQuestionAdmin(Long id, Boolean hidden);

    /**
     * 根据id查询问题详情-管理端
     * @param id 问题id
     * @return 问题详情
     */
    QuestionAdminVO queryQuestionAdminVOById(Long id);
}

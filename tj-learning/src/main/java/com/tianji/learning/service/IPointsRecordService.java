package com.tianji.learning.service;

import com.tianji.learning.domain.po.PointsRecord;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.vo.PointsStatisticsVO;
import com.tianji.learning.enums.PointsRecordType;
import com.tianji.learning.mq.message.SignInMessage;

import java.util.List;

/**
 * <p>
 * 学习积分记录，每个月底清零 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-30
 */
public interface IPointsRecordService extends IService<PointsRecord> {

    /**
     * 添加积分记录
     * @param msg 各种积分消息
     * @param type 积分类型
     */
    void addPointsRecord(SignInMessage msg, PointsRecordType type);

    /**
     * 查询我的今日积分情况
     * @return 今日积分情况
     */
    List<PointsStatisticsVO> queryMyPointsToday();

    /**
     * 创建最近的上赛季的积分明细表
     * @param id 上赛季id
     */
    void createPointsRecordLastestTable(Integer id);
}

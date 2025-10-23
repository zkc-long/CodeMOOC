package com.tianji.remark.service;

import com.tianji.remark.domain.dto.LikeRecordFormDTO;
import com.tianji.remark.domain.po.LikedRecord;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Set;

/**
 * <p>
 * 点赞记录表 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-26
 */
public interface ILikedRecordService extends IService<LikedRecord> {

    /**
     * 点赞或取消赞
     * @param dto 点赞记录表单实体
     * 改进：基于redis实现做点赞、取消赞，基于redis统计业务id的总点赞数
     */
    void addLikeRecord(LikeRecordFormDTO dto);

    /**
     * 批量查询点赞状态
     * @param bizIds 业务id集合
     * @return 当前用户点了赞的业务id集合
     * 查询当前用户对哪些业务点了赞
     * 改进：基于redis批量查询点赞状态
     * 再优化：redis使用管道(Pipelining)提高查询速度
     */
    Set<Long> getLikesStatusByBizIds(List<Long> bizIds);

    /**
     * 批量查询点赞数并发送消息到mq
     * @param bizType 业务类型
     * @param maxBizSize 每次任务取的最大业务数量
     */
    void readLikedTimesAndSendMessage(String bizType, int maxBizSize);
}

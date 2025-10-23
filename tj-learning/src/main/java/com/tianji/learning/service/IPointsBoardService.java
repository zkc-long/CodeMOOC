package com.tianji.learning.service;

import com.tianji.learning.domain.po.PointsBoard;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.query.PointsBoardQuery;
import com.tianji.learning.domain.vo.PointsBoardVO;

import javax.validation.constraints.Min;
import java.util.List;

/**
 * <p>
 * 学霸天梯榜 服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-30
 */
public interface IPointsBoardService extends IService<PointsBoard> {

    /**
     * 分页查询指定赛季的积分排行榜
     * @param query 积分排行榜分页查询条件
     * @return 积分排行榜
     * 当前赛季和历史赛季都可用
     */
    PointsBoardVO queryPointsBoardBySeason(PointsBoardQuery query);

    /**
     * 查询当前赛季/上赛季排行榜列表(Redis)
     * 当持久化上赛季数据到db时，使用此方法查询Redis中上赛季排行榜列表
     * @param key Redis的key
     * @param pageNo 页码
     * @param pageSize 每页查询数量
     * @return 当前赛季/上赛季排行榜列表
     */
    List<PointsBoard> queryCurrentBoardList(String key, @Min(value = 1, message = "页码不能小于1") Integer pageNo, @Min(value = 1, message = "每页查询数量不能小于1") Integer pageSize);
}

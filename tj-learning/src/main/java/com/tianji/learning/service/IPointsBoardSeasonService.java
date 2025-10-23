package com.tianji.learning.service;

import com.tianji.learning.domain.po.PointsBoardSeason;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-30
 */
public interface IPointsBoardSeasonService extends IService<PointsBoardSeason> {

    /**
     * 创建最近的上赛季的榜单表
     * @param id 上赛季id
     */
    void createPointsBoardLastestTable(Integer id);
}

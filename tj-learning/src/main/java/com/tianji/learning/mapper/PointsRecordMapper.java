package com.tianji.learning.mapper;

import com.tianji.learning.domain.po.PointsRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

/**
 * <p>
 * 学习积分记录，每个月底清零 Mapper 接口
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-30
 */
public interface PointsRecordMapper extends BaseMapper<PointsRecord> {

    /**
     * 创建上赛季积分明细表
     * @param tableName 表名：上赛季积分明细表名前缀拼接赛季id
     */
    @Insert("create table `${tableName}`\n" +
            "(\n" +
            "    id          bigint auto_increment comment '积分记录表id'\n" +
            "        primary key,\n" +
            "    user_id     bigint                             not null comment '用户id',\n" +
            "    type        tinyint                            not null comment '积分方式：1-课程学习，2-每日签到，3-课程问答， 4-课程笔记，5-课程评价',\n" +
            "    points      tinyint                            not null comment '积分值',\n" +
            "    create_time datetime default CURRENT_TIMESTAMP not null comment '创建时间'\n" +
            ")\n" +
            "    comment '学习积分记录，每个月底清零' charset = utf8mb4\n" +
            "                                        row_format = DYNAMIC")
    void createPointsRecordTable(@Param("tableName") String tableName);
}

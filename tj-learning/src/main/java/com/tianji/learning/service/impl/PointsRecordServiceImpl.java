package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.po.PointsRecord;
import com.tianji.learning.domain.vo.PointsStatisticsVO;
import com.tianji.learning.enums.PointsRecordType;
import com.tianji.learning.mapper.PointsRecordMapper;
import com.tianji.learning.mq.message.SignInMessage;
import com.tianji.learning.service.IPointsRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.tianji.learning.constants.LearningConstants.POINTS_RECORD_TABLE_PREFIX;

/**
 * <p>
 * 学习积分记录，每个月底清零 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-30
 */
@Service
@RequiredArgsConstructor
public class PointsRecordServiceImpl extends ServiceImpl<PointsRecordMapper, PointsRecord> implements IPointsRecordService {

    private final StringRedisTemplate redisTemplate;

    /**
     * 添加积分记录
     * @param msg 各种积分消息
     * @param type 积分类型
     */
    public void addPointsRecord(SignInMessage msg, PointsRecordType type) {
        //0.校验
        if (msg.getUserId() == null || msg.getPoints() == null) {
            return;
        }
        int realPoints = msg.getPoints();  //代表实际可以增加的积分

        //1.判断该积分类型是否有上限
        //type.maxPoints大于0就是有上限
        int maxPoints = type.getMaxPoints();
        if (maxPoints > 0) {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime dayStartTime = DateUtils.getDayStartTime(now);
            LocalDateTime dayEndTime = DateUtils.getDayEndTime(now);
            //2.如果有上限，查询该用户该积分类型下的今日已得积分
            //表：points_record，条件：userId、type、今天，结果：sum(points)
            //select sum(points) as totalPoints from points_record
            //where user_id = ? and type = ? and create_time between ? and ?
            QueryWrapper<PointsRecord> wrapper = new QueryWrapper<>();
            wrapper.select("sum(points) as totalPoints");
            wrapper.eq("user_id", msg.getUserId());
            wrapper.eq("type", type);
            wrapper.between("create_time", dayStartTime, dayEndTime);
            Map<String, Object> map = this.getMap(wrapper);
            int currentPoints = 0;  //当前用户该积分类型已得积分
            if (map != null) {
                BigDecimal totalPoints = (BigDecimal) map.get("totalPoints");
                currentPoints = totalPoints.intValue();
            }

            //3.判断已得积分是否超过上限
            if (currentPoints >= maxPoints) {
                //说明已得积分达到上限
                return;
            }

            //4.计算本次实际应该增加多少分
            if (currentPoints + realPoints > maxPoints) {
                realPoints = maxPoints - currentPoints;
            }
        }

        //5.保存积分
        PointsRecord record = new PointsRecord();
        record.setUserId(msg.getUserId());
        record.setType(type);
        record.setPoints(realPoints);  //分值
        this.save(record);

        //6.累加并保存总积分值到redis
        //采用zset结构，记录的是当前赛季的排行榜
        LocalDate now = LocalDate.now();
        String format = now.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + format;
        redisTemplate.opsForZSet().incrementScore(key, msg.getUserId().toString(), realPoints);
    }

    /**
     * 查询我的今日积分情况
     * @return 今日积分情况
     */
    public List<PointsStatisticsVO> queryMyPointsToday() {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询该用户今日积分情况
        //表：points_record，条件：userId、今天、按type分组，结果：type、sum(points)
        //select type, sum(points) as points from points_record
        //where user_id = ? and create_time between ? and ?
        //group by type
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime dayStartTime = DateUtils.getDayStartTime(now);
        LocalDateTime dayEndTime = DateUtils.getDayEndTime(now);
        QueryWrapper<PointsRecord> wrapper = new QueryWrapper<>();
        //利用points属性暂存一下结果，sum(points)代表今日每种类型已获取的积分值
        wrapper.select("type", "sum(points) as points");
        wrapper.eq("user_id", userId);
        wrapper.between("create_time", dayStartTime, dayEndTime);
        wrapper.groupBy("type");
        List<PointsRecord> list = this.list(wrapper);
        if (CollUtils.isEmpty(list)) {
            return CollUtils.emptyList();
        }

        //3.封装vo返回
        List<PointsStatisticsVO> voList = new ArrayList<>();
        for (PointsRecord record : list) {
            PointsStatisticsVO vo = new PointsStatisticsVO();
            vo.setType(record.getType().getDesc());  //积分类型的中文
            vo.setMaxPoints(record.getType().getMaxPoints());  //积分类型的上限
            vo.setPoints(record.getPoints());  //今日该积分类型已获取的积分值
            voList.add(vo);
        }
        return voList;
    }

    /**
     * 创建最近的上赛季的积分明细表
     * @param id 上赛季id
     */
    public void createPointsRecordLastestTable(Integer id) {
        getBaseMapper().createPointsRecordTable(POINTS_RECORD_TABLE_PREFIX + id);
    }
}

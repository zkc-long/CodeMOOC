package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tianji.common.domain.R;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.po.PointsRecord;
import com.tianji.learning.domain.vo.PointsStatisticsVO;
import com.tianji.learning.enums.PointsRecordType;
import com.tianji.learning.mapper.PointsRecordMapper;
import com.tianji.learning.service.IPointsRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.text.DateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static net.sf.jsqlparser.util.validation.metadata.NamedObject.user;

/**
 * <p>
 * 学习积分记录，每个月底清零 服务实现类
 * </p>
 *
 * @author fenny
 * @since 2023-11-29
 */
@Service
@RequiredArgsConstructor
public class PointsRecordServiceImpl extends ServiceImpl<PointsRecordMapper, PointsRecord> implements IPointsRecordService {

    private final StringRedisTemplate redisTemplate;

    @Override
    public void addPointsRecord(Long userId, Integer points, PointsRecordType type) {
        int maxPoints = type.getMaxPoints();
        PointsRecord record = null;
        if(maxPoints > 0){
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime begin = DateUtils.getDayStartTime(now);
            LocalDateTime end = DateUtils.getDayEndTime(now);
            record = queryUserPointsByTypeAndDate(userId, type, begin, end);
            if(record != null){
                if(record.getPoints() >= type.getMaxPoints()){
                    throw new BizIllegalException("已达到本人最大获取积分值");
                }
                //如果积分超过上限，则只记录上限值，避免积分累加溢出
                if(record.getPoints() + points > type.getMaxPoints()){
                    record.setPoints(type.getMaxPoints() - record.getPoints());
                }else{
                    //否则记录默认积分值
                    record.setPoints(points);
                }
            }
        }
        //2.mysql新增积分记录
        if(record == null) record = new PointsRecord();
        record.setPoints(points);
        record.setType(type);
        record.setUserId(userId);
        save(record);

        //3.累加更新redis用户赛季积分
        LocalDate now = LocalDate.now();
        String yyyyMM = now.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + yyyyMM;
//        System.out.println(key);
        redisTemplate.boundZSetOps(key).incrementScore(userId.toString(), points);
    }

    @Override
    public List<PointsStatisticsVO> queryMyPointsToday() {
        Long user = UserContext.getUser();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime begin = DateUtils.getDayStartTime(now);
        LocalDateTime end = DateUtils.getDayEndTime(now);
        PointsRecordType[] values = PointsRecordType.values();
        List<PointsStatisticsVO> list = new ArrayList<>();
        for (PointsRecordType value : values) {
            PointsRecord record = queryUserPointsByTypeAndDate(user, value, begin, end);
            PointsStatisticsVO vo = new PointsStatisticsVO();
            vo.setMaxPoints(value.getMaxPoints());
            vo.setType(value.getDesc());
            if(record != null){
                vo.setPoints(record.getPoints());
            }
            list.add(vo);
        }
        return list;
    }

    private PointsRecord queryUserPointsByTypeAndDate(
            Long userId, PointsRecordType type, LocalDateTime begin, LocalDateTime end) {
        QueryWrapper<PointsRecord> wrapper = new QueryWrapper<>();
        wrapper.select("SUM(points) AS points");
        wrapper.eq("user_id", userId);
        wrapper.eq("type", type.getValue());
        wrapper.between("create_time", begin, end);
        wrapper.groupBy("user_id", "type");
        return getOne(wrapper);
    }
}

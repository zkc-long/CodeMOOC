package com.tianji.learning.task;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tianji.common.utils.CollUtils;
import com.tianji.learning.domain.po.PointsBoardSeason;
import com.tianji.learning.domain.po.PointsRecord;
import com.tianji.learning.service.IPointsBoardSeasonService;
import com.tianji.learning.service.IPointsRecordService;
import com.tianji.learning.utils.TableInfoContext;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static com.tianji.learning.constants.LearningConstants.POINTS_RECORD_TABLE_PREFIX;

@Slf4j
@Component
@RequiredArgsConstructor
public class PointsRecordSeasonMigrateTask {

    private final IPointsBoardSeasonService pointsBoardSeasonService;
    private final IPointsRecordService pointsRecordService;

    /**
     * 创建上赛季(上个月)积分明细表
     */
    @XxlJob("createRecordTableJob")
    public void createPointsRecordTableOfLastSeason() {
        log.debug("正在执行创建上赛季积分明细表的任务");
        //1.获取上个月当前时间点
        LocalDate time = LocalDate.now().minusMonths(1);

        //2.查询赛季表获取赛季id
        //表：points_board_season，条件：begin_time <= time && end_time >= time
        //select * from points_board_season where begin_time <= time && end_time >= time
        PointsBoardSeason one = pointsBoardSeasonService.lambdaQuery()
                .le(PointsBoardSeason::getBeginTime, time)
                .ge(PointsBoardSeason::getEndTime, time)
                .one();
        log.debug("上赛季信息：{}", one);
        if (one == null) {
            return;
        }

        //3.创建上赛季积分明细表
        //表名：points_record_x
        pointsRecordService.createPointsRecordLastestTable(one.getId());
    }

    /**
     * 保存上赛季积分明细到新表中
     */
    @XxlJob("savePointsRecord2NewTableJob")
    public void savePointsRecord2NewTable() {
        log.debug("正在执行保存上赛季积分明细到新表的任务");
        //1.获取上个月的当前时间点
        LocalDate time = LocalDate.now().minusMonths(1);

        //2.查询上赛季信息
        //表：points_board_season，条件：begin_time <= time && end_time >= time
        //select * from points_board_season where begin_time <= time && end_time >= time
        PointsBoardSeason one = pointsBoardSeasonService.lambdaQuery()
                .le(PointsBoardSeason::getBeginTime, time)
                .ge(PointsBoardSeason::getEndTime, time)
                .one();
        log.debug("上赛季信息：{}", one);
        if (one == null) {
            return;
        }
        //获取上赛季的开始、结束时间，points_board_season表中时间格式为yyyy-MM-dd
        //而points_record表中create_time时间格式为yyyy-MM-dd HH:mm:ss，为了后续查询条件匹配进行格式转换
        LocalDateTime lastSeasonBeginTime = one.getBeginTime().atStartOfDay();
        LocalDateTime lastSeasonEndTime = one.getEndTime().atStartOfDay();

        //3.计算动态表名
        String tableName = POINTS_RECORD_TABLE_PREFIX + one.getId();
        log.debug("动态表名为：{}", tableName);

        //4.分页获取上赛季积分明细数据
        //表：points_record，条件：create_time between lastSeasonBeginTime and lastSeasonEndTime
        int shardIndex = XxlJobHelper.getShardIndex();  //当前分片索引，从0开始
        int shardTotal = XxlJobHelper.getShardTotal();  //总分片数

        int pageNo = shardIndex + 1;  //页码
        int pageSize = 1000;  //测试时改为5
        List<PointsRecord> totalPointsRecordList = new ArrayList<>();  //所有积分明细的总数据集合
        while (true) {
            log.debug("正在处理第{}页数据", pageNo);
            QueryWrapper<PointsRecord> wrapper = new QueryWrapper<>();
            wrapper.between("create_time", lastSeasonBeginTime, lastSeasonEndTime);
            wrapper.last("limit " + (pageNo - 1) * pageSize + ", " + pageSize);
            List<PointsRecord> pointsRecordList = pointsRecordService.list(wrapper);
            if (CollUtils.isEmpty(pointsRecordList)) {
                break;
            }
            totalPointsRecordList.addAll(pointsRecordList);  //将每次循环查询到的数据存入总的集合中
            pageNo += shardTotal;
        }

        //5.将动态表名存入ThreadLocal中
        //注意：与之前持久化上赛季(最近的上个月)排行榜数据到db中不同，这里不再是计算动态表名之后马上存入ThreadLocal中
        //因为之前的查询是queryCurrentBoardList方法，它并不是mybatisPlus提供的方法，而是自己写的
        //而这里的查询基于mybatisPlus的，所以在list之前存入动态表名就会出现查points_board_x而不是points_board的错误
        //又因为saveBatch也是基于mybatisPlus的，所以存入动态表名必须在list之后saveBatch之前
        //原来的逻辑是list查到某页的数据后还是在循环内saveBatch，这样会导致每次循环都存入动态表名并清空，很明显不合理
        //所以最后改为每次循环的数据存入totalPointsRecordList集合，就可以循环结束后统一存入动态表名再统一saveBatch
        TableInfoContext.setInfo(tableName);

        //6.保存总的积分明细数据到新表中
        pointsRecordService.saveBatch(totalPointsRecordList);

        //7.清空ThreadLocal中的数据
        TableInfoContext.remove();
    }

    /**
     * 删除原表中的上赛季积分明细
     */
    @XxlJob("clearLastSeasonPointsRecordJob")
    public void clearLastSeasonPointsRecord() {
        log.debug("正在执行删除原表中的上赛季积分明细的任务");
        //1.获取上个月的当前时间点
        LocalDate time = LocalDate.now().minusMonths(1);

        //2.查询上赛季信息
        //表：points_board_season，条件：begin_time <= time && end_time >= time
        //select * from points_board_season where begin_time <= time && end_time >= time
        PointsBoardSeason one = pointsBoardSeasonService.lambdaQuery()
                .le(PointsBoardSeason::getBeginTime, time)
                .ge(PointsBoardSeason::getEndTime, time)
                .one();
        log.debug("上赛季信息：{}", one);
        if (one == null) {
            return;
        }
        //获取上赛季的开始、结束时间，points_board_season表中时间格式为yyyy-MM-dd
        //而points_record表中create_time时间格式为yyyy-MM-dd HH:mm:ss，为了后续查询条件匹配进行格式转换
        LocalDateTime lastSeasonBeginTime = one.getBeginTime().atStartOfDay();
        LocalDateTime lastSeasonEndTime = one.getEndTime().atStartOfDay();

        //3.查询上赛季积分明细数据
        //表：points_record，条件：create_time between lastSeasonBeginTime and lastSeasonEndTime
        QueryWrapper<PointsRecord> wrapper = new QueryWrapper<>();
        wrapper.between("create_time", lastSeasonBeginTime, lastSeasonEndTime);
        pointsRecordService.remove(wrapper);
    }
}

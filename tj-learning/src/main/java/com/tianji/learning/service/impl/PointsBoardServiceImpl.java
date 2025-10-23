package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.po.PointsBoard;
import com.tianji.learning.domain.query.PointsBoardQuery;
import com.tianji.learning.domain.vo.PointsBoardItemVO;
import com.tianji.learning.domain.vo.PointsBoardVO;
import com.tianji.learning.mapper.PointsBoardMapper;
import com.tianji.learning.service.IPointsBoardService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.utils.TableInfoContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import javax.validation.constraints.Min;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static com.tianji.learning.constants.LearningConstants.POINTS_BOARD_TABLE_PREFIX;

/**
 * <p>
 * 学霸天梯榜 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-30
 */
@Service
@RequiredArgsConstructor
public class PointsBoardServiceImpl extends ServiceImpl<PointsBoardMapper, PointsBoard> implements IPointsBoardService {

    private final StringRedisTemplate redisTemplate;
    private final UserClient userClient;

    /**
     * 分页查询指定赛季的积分排行榜
     * @param query 积分排行榜分页查询条件
     * @return 积分排行榜
     * 当前赛季和历史赛季都可用
     */
    public PointsBoardVO queryPointsBoardBySeason(PointsBoardQuery query) {
        //1.判断是查当前赛季还是历史赛季
        //query.season：为null或者0则代表查询当前赛季
        Long season = query.getSeason();  //赛季id
        boolean isCurrent = season == null || season == 0;  //为true是当前赛季，从Redis查

        //2.获取Redis的key
        LocalDate now = LocalDate.now();
        String format = now.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + format;

        //3.查询我的排名和积分
        //根据query.season判断是查Redis还是MySQL
        PointsBoard myBoard = isCurrent ? queryMyCurrentBoard(key) : queryMyHistoryBoard(season);
        /*PointsBoard myBoard = null;
        if (isCurrent) {
            myBoard = queryMyCurrentBoard(key);
        }else {
            myBoard = queryMyHistoryBoard(season);
        }*/

        //4.分页查询赛季排行榜列表
        //根据query.season判断是查Redis还是MySQL
        List<PointsBoard> list = isCurrent
                ? queryCurrentBoardList(key, query.getPageNo(), query.getPageSize())
                : queryHistoryBoardList(query);

        //5.远程调用用户服务获取用户信息
        //封装用户id集合，远程调用，最后转map
        Set<Long> uids = list.stream().map(PointsBoard::getUserId).collect(Collectors.toSet());
        List<UserDTO> userDTOS = userClient.queryUserByIds(uids);
        if (CollUtils.isEmpty(userDTOS)) {
            throw new BizIllegalException("用户不存在");
        }
        //转map：key为用户id，value为用户名称
        Map<Long, String> userDTOMap = userDTOS.stream()
                .collect(Collectors.toMap(UserDTO::getId, c -> c.getName()));

        //6.封装vo返回
        PointsBoardVO vo = new PointsBoardVO();
        vo.setRank(myBoard.getRank());  //我的排名
        vo.setPoints(myBoard.getPoints());  //我的积分
        List<PointsBoardItemVO> voList = new ArrayList<>();
        for (PointsBoard pointsBoard : list) {
            PointsBoardItemVO itemVO = new PointsBoardItemVO();
            itemVO.setName(userDTOMap.get(pointsBoard.getUserId()));
            itemVO.setRank(pointsBoard.getRank());
            itemVO.setPoints(pointsBoard.getPoints());
            voList.add(itemVO);
        }
        vo.setBoardList(voList);
        return vo;
    }

    /**
     * 查询历史赛季排行榜列表(MySQL)
     * @param query 查询参数
     * @return 历史赛季排行榜列表
     */
    private List<PointsBoard> queryHistoryBoardList(PointsBoardQuery query) {
        //1.计算表名(指定要查询的赛季表)
        String tableName = POINTS_BOARD_TABLE_PREFIX + query.getSeason();
        TableInfoContext.setInfo(tableName);

        //2.查询数据
        Page<PointsBoard> page = this.page(query.toMpPage());

        //3.封装vo返回
        List<PointsBoard> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return CollUtils.emptyList();
        }
        for (PointsBoard record : records) {
            record.setRank(record.getId().intValue());
        }
        return records;
    }

    /**
     * 查询当前赛季/上赛季排行榜列表(Redis)
     * 当持久化上赛季数据到db时，使用此方法查询Redis中上赛季排行榜列表
     * @param key Redis的key
     * @param pageNo 页码
     * @param pageSize 每页查询数量
     * @return 当前赛季/上赛季排行榜列表
     */
    public List<PointsBoard> queryCurrentBoardList(String key, @Min(value = 1, message = "页码不能小于1") Integer pageNo, @Min(value = 1, message = "每页查询数量不能小于1") Integer pageSize) {
        //1.计算start和end的分页值
        int start = (pageNo - 1) * pageSize;
        int end = start + pageSize - 1;

        //2.利用zrevrange命令，按分数倒序分页查询
        Set<ZSetOperations.TypedTuple<String>> typedTuples = redisTemplate.opsForZSet()
                .reverseRangeWithScores(key, start, end);
        if (typedTuples == null) {
            return CollUtils.emptyList();
        }

        //3.封装vo返回
        int rank = start + 1;
        List<PointsBoard> list = new ArrayList<>();
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            String value = typedTuple.getValue();  //用户id
            Double score = typedTuple.getScore();  //积分值
            if (StringUtils.isBlank(value) || score == null) {
                continue;
            }
            PointsBoard board = new PointsBoard();
            board.setUserId(Long.valueOf(value));  //用户id
            board.setPoints(score.intValue());  //积分值
            board.setRank(rank++);
            list.add(board);
        }
        return list;
    }

    /**
     * 查询历史赛季我的积分和排名(MySQL)
     * @param season 赛季id
     * @return 历史赛季我的积分和排名
     */
    private PointsBoard queryMyHistoryBoard(Long season) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.计算表名(指定要查询的赛季表)
        String tableName = POINTS_BOARD_TABLE_PREFIX + season;
        TableInfoContext.setInfo(tableName);

        //3.查询积分
        //.oneOpt()是.one()的Optional包装版，如果查询结果为空，则返回Optional.empty()
        Optional<PointsBoard> opt = this.lambdaQuery().eq(PointsBoard::getUserId, userId).oneOpt();
        if (opt.isEmpty()) {
            return null;
        }

        //4.封装vo返回
        PointsBoard board = opt.get();  //获取实体
        board.setRank(board.getId().intValue());
        return board;
    }

    /**
     * 查询当前赛季我的积分和排名(Redis)
     * @param key Redis的key
     * @return 当前赛季我的积分和排名
     */
    private PointsBoard queryMyCurrentBoard(String key) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查询积分
        Double score = redisTemplate.opsForZSet().score(key, userId.toString());

        //3.获取排名
        Long rank = redisTemplate.opsForZSet().reverseRank(key, userId.toString());

        //4.封装vo返回
        PointsBoard board = new PointsBoard();
        board.setPoints(score == null ? 0 : score.intValue());
        board.setRank(rank == null ? 0 : rank.intValue() + 1);
        return board;
    }
}

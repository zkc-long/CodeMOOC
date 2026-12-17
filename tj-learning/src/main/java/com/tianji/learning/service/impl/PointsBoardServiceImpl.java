package com.tianji.learning.service.impl;

import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;

import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.po.PointsBoard;
import com.tianji.learning.domain.query.PointsBoardQuery;
import com.tianji.learning.domain.vo.PointsBoardItemVO;
import com.tianji.learning.domain.vo.PointsBoardVO;
import com.tianji.learning.mapper.PointsBoardMapper;
import com.tianji.learning.service.IPointsBoardService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.BoundZSetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import javax.validation.constraints.Min;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 学霸天梯榜 服务实现类
 * </p>
 *
 * @author fenny
 * @since 2023-11-29
 */
@Service
@RequiredArgsConstructor
public class PointsBoardServiceImpl extends ServiceImpl<PointsBoardMapper, PointsBoard> implements IPointsBoardService {

    private  final StringRedisTemplate redisTemplate;

    private final UserClient userClient;

    @Override
    public PointsBoardVO queryPointsBoardBySeason(PointsBoardQuery query) {
        Long user = UserContext.getUser();
        Long season = query.getSeason();
        boolean isNow = season == null || season == 0;
        LocalDateTime now = LocalDateTime.now();
        PointsBoard myBoard = isNow ? queryMyNowBoard() : queryMyOldBoard(season);
        List<PointsBoard> list = isNow ?
                queryNowBoardList(query.getPageNo(), query.getPageSize(),false) :
                queryOldBoardList(query);
        PointsBoardVO vo = new PointsBoardVO();
        if(myBoard != null){
            vo.setPoints(myBoard.getPoints());
            vo.setRank(myBoard.getRank());
        }
        if(CollUtils.isEmpty(list)){
            return vo;
        }
        Set<Long> uids = list.stream().map(PointsBoard::getUserId).collect(Collectors.toSet());
        List<UserDTO> userDTOS = userClient.queryUserByIds(uids);
        Map<Long, String> uMap = new HashMap<>(uids.size());
        if(CollUtils.isNotEmpty(userDTOS)){
            uMap = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, UserDTO::getName));
        }
        List<PointsBoardItemVO> items = new ArrayList<>(list.size());
        for (PointsBoard pointsBoard : list) {
            PointsBoardItemVO item = new PointsBoardItemVO();
            item.setRank(pointsBoard.getRank());
            item.setPoints(pointsBoard.getPoints());
            item.setName(uMap.get(pointsBoard.getUserId()));
            items.add(item);
        }
        vo.setBoardList(items);
        return vo;
    }

    @Override
    public void createPointsBoardTableBySeason(Integer season) {
        getBaseMapper().createPointsBoardTable("points_board_" + season);
    }

    private List<PointsBoard> queryOldBoardList(PointsBoardQuery query) {
        if (query.getSeason() == null) {
            throw new BadRequestException("查询历史赛季排行榜失败，赛季id不能为空");
        }
        int offset = (query.getPageNo() - 1) * query.getPageSize();
        return lambdaQuery()
                .eq(PointsBoard::getSeason, query.getSeason())
                .orderByAsc(PointsBoard::getPoints)
                .last("LIMIT " + query.getPageSize() + " OFFSET " + offset).list();
    }

    @Override
    public List<PointsBoard> queryNowBoardList(@Min(value = 1, message = "页码不能小于1") Integer pageNo, @Min(value = 1, message = "每页查询数量不能小于1") Integer pageSize, boolean toDB) {
        LocalDate now = toDB ? LocalDate.now().minusMonths(1) : LocalDate.now();
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX
                + now.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        int from = (pageNo - 1) * pageSize;
        int end = from + pageSize - 1;
        Set<ZSetOperations.TypedTuple<String>> typedTuples = redisTemplate.opsForZSet()
                .reverseRangeWithScores(key, from, end);
        if(CollUtils.isEmpty(typedTuples)) {
            return CollUtils.emptyList();
        }
        int rank = from + 1;
        List<PointsBoard> list = new ArrayList<>();
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            PointsBoard pointsBoard = new PointsBoard();
            if(typedTuple.getScore() == null|| typedTuple.getValue() == null){
                rank++;
                continue;
            }
            pointsBoard.setPoints(typedTuple.getScore().intValue());
            pointsBoard.setUserId(Long.parseLong(typedTuple.getValue()));
            pointsBoard.setRank(rank++);
            list.add(pointsBoard);
        }
        return list;
    }

    private PointsBoard queryMyOldBoard(Long season) {
        Long user = UserContext.getUser();
        if(season == null || user == null){
            throw new BadRequestException("参数错误");
        }
        PointsBoard one = lambdaQuery()
                .eq(PointsBoard::getSeason, season)
                .eq(PointsBoard::getUserId, user)
                .one();
        return null;
    }

    private PointsBoard queryMyNowBoard() {
        Long user = UserContext.getUser();
        //获取本月时间
        LocalDate now = LocalDate.now();
        String format = now.format(DateTimeFormatter.ofPattern("yyyyMM"));
        //构建key
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + format;
//        绑定key
        BoundZSetOperations<String, String> ops = redisTemplate.boundZSetOps(key);
        Double score = ops.score(user);
        Long rank = ops.reverseRank(user); // 默认升序,所以要反向获取排名
        PointsBoard result = new PointsBoard();
        result.setPoints(score == null ? 0 : score.intValue());
        result.setRank(rank == null ? 0 : rank.intValue() + 1);
        return result;
    }
}

package com.tianji.remark.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.api.dto.remark.LikedTimesDTO;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.remark.constants.RedisConstants;
import com.tianji.remark.domain.dto.LikeRecordFormDTO;
import com.tianji.remark.domain.po.LikedRecord;
import com.tianji.remark.mapper.LikedRecordMapper;
import com.tianji.remark.service.ILikedRecordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.StringRedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * <p>
 * 点赞记录表 服务实现类
 * </p>
 *
 * @author JasonYu
 * @since 2025-09-26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LikedRecordRedisServiceImpl extends ServiceImpl<LikedRecordMapper, LikedRecord> implements ILikedRecordService {

    private final RabbitMqHelper rabbitMqHelper;
    private final StringRedisTemplate redisTemplate;

    /**
     * 点赞或取消赞
     * @param dto 点赞记录表单实体
     * 改进：基于redis实现做点赞、取消赞，基于redis统计业务id的总点赞数
     */
    public void addLikeRecord(LikeRecordFormDTO dto) {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.判断是否点赞
        //dto.liked为true则是点赞，为false则是取消赞
        /*boolean flag = true;  //flag表示是否执行成功
        if (dto.getLiked()) {
            //2.1.点赞逻辑
            flag = liked(dto);
        }else {
            //2.2.取消赞逻辑
            flag = unliked(dto);
        }*/
        boolean flag = dto.getLiked() ? liked(dto, userId) : unliked(dto, userId);  //三目运算符，更加简洁
        if (!flag) {  //说明点赞或者取消赞失败
            return;
        }

        //3.统计该业务id的总点赞数
        /*Integer totalLikesNum = this.lambdaQuery()
                .eq(LikedRecord::getBizId, dto.getBizId())
                .count();*/
        //基于redis统计业务id的总点赞数
        //3.1.拼接key
        String likeBizKey = RedisConstants.LIKE_BIZ_KEY_PREFIX + dto.getBizId();
        //3.2.执行SCARD指令，统计总点赞数
        long totalLikesNum = Objects.requireNonNull(redisTemplate.opsForSet().size(likeBizKey));

        //4.执行ZADD指令，采用zset结构缓存点赞的总数
        String likesTimesKey = RedisConstants.LIKES_TIMES_KEY_PREFIX + dto.getBizType();
        redisTemplate.opsForZSet().add(
                likesTimesKey, // 业务类型
                dto.getBizId().toString(), // 业务id
                totalLikesNum
        );

        /*//4.发送消息到mq
        String routingKey = StringUtils.format(MqConstants.Key.LIKED_TIMES_KEY_TEMPLATE, dto.getBizType());
        //LikedTimesDTO msg = new LikedTimesDTO();
        //msg.setBizId(dto.getBizId());
        //msg.setLikedTimes(totalLikesNum);
        //在LikedTimesDTO上加@Builder注解，就可以通过builder方式来构建对象，更加简洁
        //LikedTimesDTO msg = LikedTimesDTO.builder().bizId(dto.getBizId()).likedTimes(totalLikesNum).build();
        //还有一种方法，将LikedTimesDTO上注解改为@AllArgsConstructor(staticName = "of")
        //底层还是new，只不过生成了一个以of为名称的静态方法
        LikedTimesDTO msg = LikedTimesDTO.of(dto.getBizId(), totalLikesNum);
        log.debug("发送点赞消息，消息内容{}", msg);
        rabbitMqHelper.send(
                MqConstants.Exchange.LIKE_RECORD_EXCHANGE,
                routingKey,
                msg);*/
    }

    /**
     * 批量查询点赞状态
     * @param bizIds 业务id集合
     * @return 当前用户点了赞的业务id集合
     * 查询当前用户对哪些业务点了赞
     * 改进：基于redis批量查询点赞状态
     * 再优化：redis使用管道(Pipelining)提高查询速度
     */
    public Set<Long> getLikesStatusByBizIds(List<Long> bizIds) {
        // 1.获取当前登录用户id
        Long userId = UserContext.getUser();

        // 2.批量查询点赞状态，使用管道(Pipelining)提高查询速度
        //使用场景：短时间执行大量redis命令
        List<Object> objects = redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            StringRedisConnection src = (StringRedisConnection) connection;
            for (Long bizId : bizIds) {
                String key = RedisConstants.LIKE_BIZ_KEY_PREFIX + bizId;
        //      redis用于判断uid是否存在与set集合中命令
                src.sIsMember(key, userId.toString());  //存进集合的结果是boolean类型，点过赞为true，没点过赞为false
            }
            return null;
        });

        // 3.返回结果
        return IntStream.range(0, objects.size()) // 创建从0到集合size的流，其实就是循环
                .filter(i -> (boolean) objects.get(i)) // 遍历每个元素，保留结果为true的角标i
                .mapToObj(bizIds::get)// 用角标i取bizIds中的对应数据，就是点赞过的id
                .collect(Collectors.toSet());// 收集

        /*//0.校验
        if (CollUtils.isEmpty(bizIds)) {
            return CollUtils.emptySet();
        }

        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.查点赞记录表
        //表：liked_record，条件：userId、in bizIds
        List<LikedRecord> recordList = this.lambdaQuery()
                .eq(LikedRecord::getUserId, userId)
                .in(LikedRecord::getBizId, bizIds)
                .list();

        //3.将查询到的bizId转集合返回
        Set<Long> likedBizIds = recordList.stream().map(LikedRecord::getBizId).collect(Collectors.toSet());
        //5.返回当前用户点了赞的业务id集合
        return likedBizIds;*/

        /*//1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.循环遍历bizIds
        Set<Long> likedBizIds = new HashSet<>();
        if (CollUtils.isEmpty(bizIds)) {
            return CollUtils.emptySet();
        }
        for (Long bizId : bizIds) {
            String likeBizKey = RedisConstants.LIKE_BIZ_KEY_PREFIX + bizId;
            //3.判断当前用户是否点赞当前业务
            //即判断该业务id的点赞用户id集合中是否包含当前用户id
            Boolean member = redisTemplate.opsForSet().isMember(likeBizKey, userId.toString());
            //4.如果有当前用户id则存入新集合
            if (member) {
                likedBizIds.add(bizId);
            }
        }

//        //0.校验
//        if (CollUtils.isEmpty(bizIds)) {
//            return CollUtils.emptySet();
//        }
//
//        //1.获取当前登录用户id
//        Long userId = UserContext.getUser();
//
//        //2.查点赞记录表
//        //表：liked_record，条件：userId、in bizIds
//        List<LikedRecord> recordList = this.lambdaQuery()
//                .eq(LikedRecord::getUserId, userId)
//                .in(LikedRecord::getBizId, bizIds)
//                .list();
//
//        //3.将查询到的bizId转集合返回
//        Set<Long> likedBizIds = recordList.stream().map(LikedRecord::getBizId).collect(Collectors.toSet());
        //5.返回当前用户点了赞的业务id集合
        return likedBizIds;*/
    }

    /**
     * 批量查询点赞数并发送消息到mq
     * @param bizType 业务类型
     * @param maxBizSize 每次任务取的最大业务数量
     */
    public void readLikedTimesAndSendMessage(String bizType, int maxBizSize) {
        //1.拼接key  likes:times:type:QA  likes:times:type:NOTE
        String likesTimesKey = RedisConstants.LIKES_TIMES_KEY_PREFIX + bizType;

        List<LikedTimesDTO> list = new ArrayList<>();
        //2.执行popmin命令(获取并移除)，从redis的zset结构中，按分数排序，取maxBizSize个业务点赞信息
        Set<ZSetOperations.TypedTuple<String>> typedTuples = redisTemplate
                .opsForZSet().popMin(likesTimesKey, maxBizSize);
        if(CollUtils.isEmpty(typedTuples)) {
            return;
        }
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            String bizId = typedTuple.getValue();
            Double likedTimes = typedTuple.getScore();
            if (StringUtils.isBlank(bizId) || likedTimes == null) {  //本次获取的数据有问腿
                continue;  //继续下一次循环
            }
            //3.封装LikedTimesDTO消息数据
            LikedTimesDTO msg = LikedTimesDTO.of(Long.valueOf(bizId), likedTimes.intValue());
            list.add(msg);
        }

        //4.发送消息到mq
        if (CollUtils.isNotEmpty(list)) {
            log.debug("发送点赞消息，消息内容{}", list);
            //{}.times.changed  QA.times.changed  NOTE.times.changed
            String routingKey = StringUtils.format(MqConstants.Key.LIKED_TIMES_KEY_TEMPLATE, bizType);
            rabbitMqHelper.send(
                    MqConstants.Exchange.LIKE_RECORD_EXCHANGE,
                    routingKey,
                    list);
        }
    }

    /**
     * 取消赞
     * @param dto 点赞记录表单实体
     * @return 返回true表示取消赞成功，false表示取消赞失败
     * 改进：基于redis做取消赞
     */
    private boolean unliked(LikeRecordFormDTO dto, Long userId) {
        //1.拼接key
        String likeBizKey = RedisConstants.LIKE_BIZ_KEY_PREFIX + dto.getBizId();

        //2.执行SREM命令，通过redisTemplate模板类从redis的set结构中删除点赞记录
        //redisTemplate.boundSetOps(key).remove(userId.toString());  第一种写法
        Long result = redisTemplate.opsForSet().remove(likeBizKey, userId.toString());  //第二种写法(常用)
        return result != null && result > 0;  //取消赞成功的话result为1

        /*//1.判断点赞记录是否存在
        //表：liked_record，条件：userId、bizId(联合唯一索引)
        LikedRecord record = this.lambdaQuery()
                .eq(LikedRecord::getUserId, userId)
                .eq(LikedRecord::getBizId, dto.getBizId())
                .one();
        if (record == null) {  //点赞记录不存在，说明之前没有点过赞，直接返回false表示取消赞失败
            return false;
        }

        //2.点赞记录存在，删除表中点赞记录
        return this.removeById(record.getId());  //直接根据主键id删除*/
    }

    /**
     * 点赞
     * @param dto 点赞记录表单实体
     * @return 返回true表示点赞成功，false表示点赞失败
     * 改进：基于redis做点赞
     */
    private boolean liked(LikeRecordFormDTO dto, Long userId) {
        //1.拼接key
        String likeBizKey = RedisConstants.LIKE_BIZ_KEY_PREFIX + dto.getBizId();

        //2.执行SADD命令，通过redisTemplate模板类往redis的set结构中添加点赞记录
        //redisTemplate.boundSetOps(key).add(userId.toString());  第一种写法
        Long result = redisTemplate.opsForSet().add(likeBizKey, userId.toString());  //第二种写法(常用)
        return result != null && result > 0;  //点赞成功的话result为1

        /*//1.判断点赞记录是否存在
        //表：liked_record，条件：userId、bizId(联合唯一索引)
        LikedRecord record = this.lambdaQuery()
                .eq(LikedRecord::getUserId, userId)
                .eq(LikedRecord::getBizId, dto.getBizId())
                .one();
        if (record != null) {  //点赞记录已存在，说明之前点过赞，直接返回false表示点赞失败
            return false;
        }

        //2.点赞记录不存在，新增点赞记录到表中
        LikedRecord likedRecord = new LikedRecord();
        likedRecord.setUserId(userId);
        likedRecord.setBizId(dto.getBizId());
        likedRecord.setBizType(dto.getBizType());
        return this.save(likedRecord);*/
    }
}

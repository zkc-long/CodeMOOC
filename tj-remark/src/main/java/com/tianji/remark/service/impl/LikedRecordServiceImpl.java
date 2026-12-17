package com.tianji.remark.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.utils.*;
import com.tianji.remark.domain.dto.LikeRecordFormDTO;
import com.tianji.remark.domain.dto.LikedTimesDTO;
import com.tianji.remark.domain.po.LikedRecord;
import com.tianji.remark.mapper.LikedRecordMapper;
import com.tianji.remark.service.ILikedRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AmqpTemplate;
import org.springframework.stereotype.Service;
import com.tianji.common.constants.MqConstants.*;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
//
///**
// * <p>
// * 点赞记录表 服务实现类
// * </p>
// *
// * @author JasonYu
// * @since 2025-09-26
// */
@Slf4j
//@Service
@RequiredArgsConstructor
public class LikedRecordServiceImpl extends ServiceImpl<LikedRecordMapper, LikedRecord> implements ILikedRecordService {

    private final RabbitMqHelper rabbitMqHelper;
//    private final AmqpTemplate amqpTemplate;

    @Override
    public void addLikeRecord(LikeRecordFormDTO dto) {
        boolean success = dto.getLiked()? like(dto) : unlike(dto);
        if(!success){
            return;
        }
        Integer count = lambdaQuery()
                .eq(LikedRecord::getBizId, dto.getBizId())
                .count();

        rabbitMqHelper.send(
                Exchange.LIKE_RECORD_EXCHANGE,
                StringUtils.format(Key.LIKED_TIMES_KEY_TEMPLATE, dto.getBizType()),
                LikedTimesDTO.of(dto.getBizId(), count));
    }

    private boolean unlike(LikeRecordFormDTO dto) {
        return remove(new QueryWrapper<LikedRecord>().lambda()
                .eq(LikedRecord::getId, UserContext.getUser())
                .eq(LikedRecord::getBizId, dto.getBizId())
                .eq(LikedRecord::getBizType, dto.getBizType()));
    }

    private boolean like(LikeRecordFormDTO dto) {
        Long user = UserContext.getUser();
        Integer count = lambdaQuery()
                .eq(LikedRecord::getUserId, user)
                .eq(LikedRecord::getBizId, dto.getBizId())
                .eq(LikedRecord::getBizType, dto.getBizType())
                .count();
        if(count > 0){
            return false;
        }
        LikedRecord lk = BeanUtils.copyProperties(dto, LikedRecord.class);
        save(lk);
        return true;
    }

    @Override
    public Set<Long> getLikesStatusByBizIds(List<Long> bizIds) {
        Long user = UserContext.getUser();
        lambdaQuery()
                .in(LikedRecord::getBizId, bizIds)
                .eq(LikedRecord::getUserId, user)
                .list();
        return list().stream().map(LikedRecord::getBizId).collect(Collectors.toSet());
    }

    @Override
    public void readLikedTimesAndSendMessage(String bizType, int maxBizSize) {



    }
//
//    /**
//     * 点赞或取消赞
//     * @param dto 点赞记录表单实体
//     */
//    public void addLikeRecord(LikeRecordFormDTO dto) {
//        //1.获取当前登录用户id
//        Long userId = UserContext.getUser();
//
//        //2.判断是否点赞
//        //dto.liked为true则是点赞，为false则是取消赞
//        /*boolean flag = true;  //flag表示是否执行成功
//        if (dto.getLiked()) {
//            //2.1.点赞逻辑
//            flag = liked(dto);
//        }else {
//            //2.2.取消赞逻辑
//            flag = unliked(dto);
//        }*/
//        boolean flag = dto.getLiked() ? liked(dto, userId) : unliked(dto, userId);  //三目运算符，更加简洁
//        if (!flag) {  //说明点赞或者取消赞失败
//            return;
//        }
//
//        //3.统计该业务id的总点赞数
//        Integer totalLikesNum = this.lambdaQuery()
//                .eq(LikedRecord::getBizId, dto.getBizId())
//                .count();
//
//        //4.发送消息到mq
//        String routingKey = StringUtils.format(MqConstants.Key.LIKED_TIMES_KEY_TEMPLATE, dto.getBizType());
//        /*LikedTimesDTO msg = new LikedTimesDTO();
//        msg.setBizId(dto.getBizId());
//        msg.setLikedTimes(totalLikesNum);*/
//        //在LikedTimesDTO上加@Builder注解，就可以通过builder方式来构建对象，更加简洁
//        //LikedTimesDTO msg = LikedTimesDTO.builder().bizId(dto.getBizId()).likedTimes(totalLikesNum).build();
//        //还有一种方法，将LikedTimesDTO上注解改为@AllArgsConstructor(staticName = "of")
//        //底层还是new，只不过生成了一个以of为名称的静态方法
//        LikedTimesDTO msg = LikedTimesDTO.of(dto.getBizId(), totalLikesNum);
//        log.debug("发送点赞消息，消息内容{}", msg);
//        rabbitMqHelper.send(
//                MqConstants.Exchange.LIKE_RECORD_EXCHANGE,
//                routingKey,
//                msg);
//    }
//
//    /**
//     * 批量查询点赞状态
//     * @param bizIds 业务id集合
//     * @return 当前用户点了赞的业务id集合
//     * 查询当前用户对哪些业务点了赞
//     */
//    public Set<Long> getLikesStatusByBizIds(List<Long> bizIds) {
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
//        return likedBizIds;
//    }
//
//    /**
//     * 取消赞
//     * @param dto 点赞记录表单实体
//     * @return 返回true表示取消赞成功，false表示取消赞失败
//     */
//    private boolean unliked(LikeRecordFormDTO dto, Long userId) {
//        //1.判断点赞记录是否存在
//        //表：liked_record，条件：userId、bizId(联合唯一索引)
//        LikedRecord record = this.lambdaQuery()
//                .eq(LikedRecord::getUserId, userId)
//                .eq(LikedRecord::getBizId, dto.getBizId())
//                .one();
//        if (record == null) {  //点赞记录不存在，说明之前没有点过赞，直接返回false表示取消赞失败
//            return false;
//        }
//
//        //2.点赞记录存在，删除表中点赞记录
//        return this.removeById(record.getId());  //直接根据主键id删除
//    }
//
//    /**
//     * 点赞
//     * @param dto 点赞记录表单实体
//     * @return 返回true表示点赞成功，false表示点赞失败
//     */
//    private boolean liked(LikeRecordFormDTO dto, Long userId) {
//        //1.判断点赞记录是否存在
//        //表：liked_record，条件：userId、bizId(联合唯一索引)
//        LikedRecord record = this.lambdaQuery()
//                .eq(LikedRecord::getUserId, userId)
//                .eq(LikedRecord::getBizId, dto.getBizId())
//                .one();
//        if (record != null) {  //点赞记录已存在，说明之前点过赞，直接返回false表示点赞失败
//            return false;
//        }
//
//        //2.点赞记录不存在，新增点赞记录到表中
//        LikedRecord likedRecord = new LikedRecord();
//        likedRecord.setUserId(userId);
//        likedRecord.setBizId(dto.getBizId());
//        likedRecord.setBizType(dto.getBizType());
//        return this.save(likedRecord);
//    }
}


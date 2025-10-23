package com.tianji.learning.mq;

import com.tianji.api.dto.remark.LikedTimesDTO;
import com.tianji.common.constants.MqConstants;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.service.IInteractionReplyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class LikedTimesChangeListener {

    private final IInteractionReplyService replyService;

    /**
     * 监听回答或评论点赞数变更的消息(QA问答系统)
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "qa.liked.times.queue", durable = "true"),
            exchange = @Exchange(value = MqConstants.Exchange.LIKE_RECORD_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.QA_LIKED_TIMES_KEY))
    public void listenReplyLikedTimesChange(List<LikedTimesDTO> list) {
        log.info("监听到回答或评论的点赞数变更的消息：{}", list);

        //消息转po
        List<InteractionReply> replyList = new ArrayList<>();
        for (LikedTimesDTO dto : list) {
            InteractionReply reply = new InteractionReply();
            reply.setId(dto.getBizId());  //回答或评论id
            reply.setLikedTimes(dto.getLikedTimes());  //点赞数
            replyList.add(reply);
        }

        //批量更新
        replyService.updateBatchById(replyList);
    }
    /*public void listenReplyLikedTimesChange(LikedTimesDTO dto) {
        log.info("监听到回答或评论{}的点赞数变更:{}", dto.getBizId(), dto.getLikedTimes());
        InteractionReply reply = replyService.getById(dto.getBizId());
        if (reply == null) {
            log.warn("监听到的点赞数变更消息，但{}不存在", dto.getBizId());
            return;  //不要抛异常，否则会一直重试
        }
        reply.setLikedTimes(dto.getLikedTimes());
        replyService.updateById(reply);
    }*/
}

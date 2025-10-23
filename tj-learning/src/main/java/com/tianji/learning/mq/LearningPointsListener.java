package com.tianji.learning.mq;

import com.tianji.common.constants.MqConstants;
import com.tianji.learning.enums.PointsRecordType;
import com.tianji.learning.mq.message.SignInMessage;
import com.tianji.learning.service.IPointsRecordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 监听积分消息
 * 消费消息，用于保存积分
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class LearningPointsListener {

    private final IPointsRecordService pointsRecordService;

    /**
     * 监听签到的消息，保存签到增加的积分
     * @param msg 签到的消息
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "sign.points.queue", durable = "true"),
            exchange = @Exchange(value = MqConstants.Exchange.LEARNING_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.SIGN_IN))
    public void listenSignInMessage(SignInMessage msg) {
        log.info("监听到签到的消息：{}，保存签到增加的积分", msg);
        pointsRecordService.addPointsRecord(msg, PointsRecordType.SIGN);
    }

    /**
     * 监听写问答的消息，保存写问答增加的积分
     * @param msg 写问答的消息
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "qa.points.queue", durable = "true"),
            exchange = @Exchange(value = MqConstants.Exchange.LEARNING_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.WRITE_REPLY))
    public void listenWriteReplyMessage(SignInMessage msg) {
        log.info("监听到写问答的消息：{}，保存写问答增加的积分", msg);
        pointsRecordService.addPointsRecord(msg, PointsRecordType.QA);
    }

    /**
     * 监听学习小节的消息，保存学习小节增加的积分
     * @param msg 学习小节的消息
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "learning.points.queue", durable = "true"),
            exchange = @Exchange(value = MqConstants.Exchange.LEARNING_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.LEARN_SECTION))
    public void listenLearnSectionMessage(SignInMessage msg) {
        log.info("监听到学习小节的消息：{}，保存学习小节增加的积分", msg);
        pointsRecordService.addPointsRecord(msg, PointsRecordType.LEARNING);
    }
}

package com.tianji.promotion.handler;

import com.tianji.common.constants.MqConstants;
import com.tianji.promotion.domain.dto.UserCouponDTO;
import com.tianji.promotion.service.IUserCouponService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class PromotionMqHandler {

    private final IUserCouponService userCouponService;

    /**
     * 监听领取优惠券发送的信息
     * @param msg 领取优惠券发送的信息
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "coupon.receive.queue", durable = "true"),
            exchange = @Exchange(value = MqConstants.Exchange.PROMOTION_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.COUPON_RECEIVE))
    public void listenCouponReceiveMessage(UserCouponDTO msg) {
        log.debug("监听到领取优惠券发送的消息：{}", msg);

        userCouponService.createUserCouponAfterMQMessage(msg);
    }

    /**
     * 监听兑换码兑换优惠券发送的信息
     * @param msg 兑换码兑换优惠券发送的信息
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "coupon.exchange.queue", durable = "true"),
            exchange = @Exchange(value = MqConstants.Exchange.PROMOTION_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.COUPON_EXCHANGE))
    public void listenCouponExchangeMessage(UserCouponDTO msg) {
        log.debug("监听到兑换码兑换优惠券发送的消息：{}", msg);

        userCouponService.createUserCouponAfterMQMessage(msg);
    }
}

package com.tianji.learning.mq;

import com.tianji.api.dto.trade.OrderBasicDTO;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.utils.CollUtils;
import com.tianji.learning.service.ILearningLessonService;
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
@RequiredArgsConstructor  //使用构造器，Lombok是在编译期生成相应的方法
public class LessonChangeListener {

    final ILearningLessonService lessonService;
    //通过构造器注入，Spring官方推荐的注入方式，当然用@Autowired注解注入也可以
    /*public LessonChangeListener(ILearningLessonService lessonService) {
        this.lessonService = lessonService;
    }*/

    /**
     * 监听订单支付或课程报名的信息
     * @param dto 订单信息
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "learning.lesson.pay.queue", durable = "true"),
            exchange = @Exchange(name = MqConstants.Exchange.ORDER_EXCHANGE, type = ExchangeTypes.TOPIC),
            key =MqConstants.Key.ORDER_PAY_KEY
    ))
    public void listenLessonPay(OrderBasicDTO dto) {
        //1.校验(健壮性处理)
        if (dto == null || dto.getUserId() == null || CollUtils.isEmpty(dto.getCourseIds())) {
            //数据有误，无需处理(不要抛异常，否则会开启重试)
            log.error("listenLessonPay接收到MQ消息有误，订单数据为空");
            return;
        }

        //2.调用service，保存课程到课表
        log.debug("监听到用户{}的订单{}，需要添加课程{}到课表中", dto.getUserId(), dto.getOrderId(), dto.getCourseIds());
        lessonService.addUserLessons(dto.getUserId(), dto.getCourseIds());
    }

    /**
     * 监听课程退款或删除课程的消息
     * @param dto 订单信息
     */
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "learning.lesson.refund.queue", durable = "true"),
            exchange = @Exchange(name = MqConstants.Exchange.ORDER_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.ORDER_REFUND_KEY
    ))
    public void listenCourseRefund(OrderBasicDTO dto) {
        //1.校验(健壮性处理)
        if (dto == null || dto.getUserId() == null || CollUtils.isEmpty(dto.getCourseIds())) {
            //数据有误，无需处理(不要抛异常，否则会开启重试)
            log.error("listenCourseRefund接收到MQ消息有误，订单数据为空");
            return;
        }
        //2.调用service，删除课程
        log.debug("监听到用户{}的订单{}要退款，需要从课表中删除课程{}", dto.getUserId(), dto.getOrderId(), dto.getCourseIds());
        lessonService.deleteCourseFromLesson(dto.getUserId(), dto.getCourseIds().get(0));
    }
}

package com.tianji.learning.service.impl;

import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.vo.SignResultVO;
import com.tianji.learning.mq.message.SignInMessage;
import com.tianji.learning.service.ISignRecordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SignRecordServiceImpl implements ISignRecordService {

    private final StringRedisTemplate redisTemplate;
    private final RabbitMqHelper mqHelper;

    /**
     * 签到
     * @return 签到结果
     */
    public SignResultVO addSignRecords() {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.拼接key
//        SimpleDateFormat format = new SimpleDateFormat("yyyyMM");
//        format.format(new Date());
        LocalDate now = LocalDate.now();  //当前时间的年月
        String format = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));  //得到:年月格式的字符串
        String key = RedisConstants.SIGN_RECORD_KEY_PREFIX + userId.toString() + format;

        //3.利用bitset命令，将签到记录保存到redis的bitmap结构中
        //需要校验是否已签到，如果返回为true表示已签到
        int offset = now.getDayOfMonth() - 1;  //偏移量
        Boolean setBit = redisTemplate.opsForValue().setBit(key, offset, true);
        if (setBit) {
            //说明当天已经签过到了
            throw new BizIllegalException("不能重复签到");
        }

        //4.计算连续签到的天数
        int signDays = countSignDays(key, now.getDayOfMonth());

        //5.计算连续签到的奖励积分
        int rewardPoints = 0;  //代表连续签到的奖励积分
        switch (signDays) {  //用switch-case写更好
            case 7:
                rewardPoints = 10;
                break;
            case 14:
                rewardPoints = 20;
                break;
            case 28:
                rewardPoints = 40;
                break;
        }
        /*if (signDays == 7) {
            rewardPoints = 10;
        }else if (signDays == 14) {
            rewardPoints = 20;
        }else if (signDays == 28) {
            rewardPoints = 40;
        }*/

        //6.保存积分(发送消息到mq)
        mqHelper.send(
                MqConstants.Exchange.LEARNING_EXCHANGE,
                MqConstants.Key.SIGN_IN,
                SignInMessage.of(userId, rewardPoints + 1));  //签到积分是基本得分+奖励积分

        //7.封装vo返回
        SignResultVO vo = new SignResultVO();
        vo.setSignDays(signDays);
        vo.setRewardPoints(rewardPoints);
        return vo;
    }

    /**
     * 查询签到记录
     * @return 签到记录
     */
    public Byte[] querySignRecords() {
        //1.获取当前登录用户id
        Long userId = UserContext.getUser();

        //2.拼接key
        LocalDate now = LocalDate.now();  //当前时间的年月
        String format = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));  //得到:年月格式的字符串
        String key = RedisConstants.SIGN_RECORD_KEY_PREFIX + userId.toString() + format;

        //3.利用bitfield命令，查询本月第1天到今天所有的签到记录
        int dayOfMonth = now.getDayOfMonth();
        //bitfield key get u天数 0
        List<Long> bitField = redisTemplate.opsForValue().bitField(key,
                BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth))
                        .valueAt(0));
        if (CollUtils.isEmpty(bitField)) {
            return new Byte[0];
        }
        Long num = bitField.get(0);
        int offset = dayOfMonth - 1;

        //4.利用与运算和位移，封装结果
        Byte[] arr = new Byte[dayOfMonth];
        while (offset >= 0) {
            arr[offset] = (byte) (num & 1);  //计算最后一天是否签到，赋值到数组中
            offset--;
            num = num >>> 1;  //右移
        }
        return arr;
    }

    /**
     * 计算连续签到的天数
     * @param key redis缓存中签到记录的key
     * @param dayOfMonth 本月的第1天到今天的天数
     * @return 连续签到的天数
     * 严格来说是计算从今天往前推的连续签到天数，而不是本月到今天为止最大的连续签到天数
     */
    private int countSignDays(String key, int dayOfMonth) {
        //1.求本月第1天到今天的所有签到数据
        //利用bitfield命令，得到的是十进制
        //bitfield key get u天数 0
        List<Long> bitField = redisTemplate.opsForValue().bitField(key,
                BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth))
                        .valueAt(0));
        if (CollUtils.isEmpty(bitField)) {
            return 0;
        }
        long num = bitField.get(0);  //本月第1天到今天的签到数据，拿到的是十进制
        log.debug("十进制值num为：{}", num);

        //2.num转二进制，从后往前推一共有多少个1(与预算、右移一位)
        int counter = 0;  //计数器
        while ((num & 1) == 1) {
            counter++;
            num = num >>> 1;  //右移一位
        }

        return counter;
    }
}

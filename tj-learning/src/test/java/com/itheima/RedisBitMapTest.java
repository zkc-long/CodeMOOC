package com.itheima;

import com.tianji.learning.LearningApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

@SpringBootTest(classes = LearningApplication.class)
public class RedisBitMapTest {

    @Autowired
    StringRedisTemplate redisTemplate;

    @Test
    public void testSetBit(){
        //对test116第5天做签到
        //返回结果代表offset为4的原来的值
        Boolean setBit = redisTemplate.opsForValue().setBit("test116", 4, true);
        System.out.println(setBit);
        if (setBit) {
            //说明当前已经签过到了
            //抛异常
        }
    }

    @Test
    public void testBitField() {
        //取第1天到第3天的签到记录，redis的bitmap存的是二进制，取出来是十进制
        //bitfield test116 get u3 0
        //真正传参是可以传集合的，所以结果也是集合，但是我们这里实际集合中就是一个值
        List<Long> list = redisTemplate.opsForValue().bitField("test116",  //取test116
                BitFieldSubCommands.create()
                        .get(BitFieldSubCommands.BitFieldType.unsigned(3))  //取3位转换为无符号十进制
                        .valueAt(0));//从第1位开始取
        Long aLong = list.get(0);
        System.out.println(aLong);
    }
}

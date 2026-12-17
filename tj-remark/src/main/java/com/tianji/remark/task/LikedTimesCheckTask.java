package com.tianji.remark.task;

import com.tianji.remark.service.ILikedRecordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConfigurationProperties(prefix = "tj.remark.liked")
public class LikedTimesCheckTask {

    private static final List<String> BIZ_TYPES = List.of("QA", "NOTE");  //业务类型
    private static final int MAX_BIZ_SIZE = 30;  //任务每次取的最大biz数量，防止一次性往mq发送太多消息
    private final ILikedRecordService likedRecordService;

    //每20秒执行一次，将redis中业务类型下面某业务的点赞总数发送消息到mq
    //@Scheduled(cron = "0/20 * * * * ?")
    @Scheduled(fixedDelay = 20000)  //单位：毫秒
    public void checkLikedTimes() {
        log.debug("开始执行点赞数检查任务");
        for (String bizType : BIZ_TYPES) {
            likedRecordService.readLikedTimesAndSendMessage(bizType, MAX_BIZ_SIZE);
        }
    }
}

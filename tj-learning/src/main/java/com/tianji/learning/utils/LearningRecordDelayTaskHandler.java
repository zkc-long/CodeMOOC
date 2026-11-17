package com.tianji.learning.utils;

import com.tianji.common.utils.JsonUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.*;

/**
 * 实现学习记录缓存和延时任务的工具类
 */
@Component
@RequiredArgsConstructor
public class LearningRecordDelayTaskHandler {

    private static final Logger log = LoggerFactory.getLogger(LearningRecordDelayTaskHandler.class);
    private final StringRedisTemplate redisTemplate;
    private final DelayQueue<DelayTask<RecordTaskData>> delayQueue = new DelayQueue<>();
    private final static String RECORD_KEY_TEMPLATE = "learning:record:{}";
    private final LearningRecordMapper recordMapper;
    private final ILearningLessonService lessonService;
    private static volatile boolean begin = true; // 用于控制延时任务

    // 创建线程池
    static ThreadPoolExecutor poolExecutor = new ThreadPoolExecutor(
            5, 16, 60,
            TimeUnit.SECONDS, new LinkedBlockingDeque<>(10));


    @PreDestroy // 在容器销毁之前执行
    public void destroy(){
        begin = false;
        log.debug("延时任务停止执行!");
    }

    @PostConstruct // 在构建之后执行
    public void init(){
//        开启异步任务
        CompletableFuture.runAsync(this::handelDelayTask);
    }

    public void handelDelayTask() {
        while (begin) {
            try{
//                获取到期的延时任务
                DelayTask<RecordTaskData> take = delayQueue.take();
//                log.debug("获取到take{}",take);
                poolExecutor.submit(new Runnable() {
                    @Override
                    public void run() {
                        RecordTaskData data = take.getData();
//                查询缓存
                        LearningRecord record = readRecordCache(data.getLessonId(), data.getSectionId());
                        if(null == record){
                            return;
                        }
//                比较数据
                        if(!data.getMoment().equals(record.getMoment())){
//                    不一致,代表最新的数据已经覆盖
                            return;
                        }
//                    一致,更新数据库信息
//                    - 更新学习记录的moment
                        record.setFinished(null); // 置空不更新该字段
//                        log.debug("更新数据库记录!{}", record);
                        recordMapper.updateById(record);
//                    - 更新课表最新学习信息
                        LearningLesson lesson = new LearningLesson();
                        lesson.setId(data.getLessonId());
                        lesson.setLatestLearnTime(LocalDateTime.now());
                        lesson.setLatestSectionId(data.getSectionId());
                        lessonService.updateById(lesson);

                        log.debug("准备更新数据库");
                    }
                });
            }catch (Exception e){
                log.error(e.getMessage());
            }
        }
    }

    public void addLearningRecordTask(LearningRecord record) {
//        添加数据到redis缓存
        writeRecordCache(record);
//        提交延迟任务到延迟队列
        log.debug("提交延迟任务到延迟队列");
        delayQueue.add(new DelayTask<>(Duration.ofSeconds(20), new RecordTaskData(record)));
    }

    private void writeRecordCache(LearningRecord record) {
        log.debug("更新学习记录的缓存数据");
        try{
//        数据转换
            RecordCacheData data = new RecordCacheData(record);
            String json = JsonUtils.toJsonStr(data);
//        写入redis
            String key = StringUtils.format(RECORD_KEY_TEMPLATE, record.getLessonId());
            redisTemplate.opsForHash().put(key, record.getSectionId().toString(), json);
//        设置过期时间
            redisTemplate.expire(key, Duration.ofSeconds(40));
        }catch (Exception e){
            log.error("更新学习记录缓存异常", e);
        }

    }

    public LearningRecord readRecordCache(Long lessonId, Long sectionId) {
//        读取redis数据
        try {
            String key = StringUtils.format(RECORD_KEY_TEMPLATE, lessonId);
            Object o = redisTemplate.opsForHash().get(key, sectionId.toString());
            if (o == null) {
                return null;
            }
//            数据检查和转换
            return JsonUtils.toBean(o.toString(), LearningRecord.class);
        } catch (Exception e) {
            log.error("缓存读取异常", e);
            return null;
        }
    }

    public void cleanRecordCache(Long lessonId, Long sectionId) {
//        删除数据
        String key = StringUtils.format(RECORD_KEY_TEMPLATE, lessonId);
        redisTemplate.opsForHash().delete(key, sectionId.toString());
    }

    /**
     * 封装redis中的学习记录缓存数据
     */
    @Data
    @NoArgsConstructor
    private static class RecordCacheData{
        private Long id;
        private Integer moment;
        private Boolean finished;

        public RecordCacheData(LearningRecord record) {
            this.moment = record.getMoment();
            this.id = record.getId();
            this.finished = record.getFinished();
        }
    }

    /**
     * 封装查询数据所需的字段,用于判断延时任务的执行
     */
    @Data
    @NoArgsConstructor
    private static class RecordTaskData {
        private Long lessonId;
        private Long sectionId;
        private Integer moment;

        public RecordTaskData(LearningRecord record) {
            this.lessonId = record.getLessonId();
            this.sectionId = record.getSectionId();
            this.moment = record.getMoment();
        }
    }
}

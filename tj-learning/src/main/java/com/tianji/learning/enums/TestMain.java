package com.tianji.learning.enums;

import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tianji.learning.domain.po.LearningLesson;

public class TestMain {
    public static void main(String[] args) throws JsonProcessingException {
        //fastjson转换时，默认属性为null的字段不处理
        LearningLesson lesson = new LearningLesson();
        lesson.setId(1L);
        lesson.setCourseId(2L);
        lesson.setStatus(LessonStatus.EXPIRED);
        String fastjson = JSON.toJSONString(lesson);
        System.out.println(fastjson);
        //{"courseId":2,"id":1,"status":"EXPIRED"}


        //jackson转换时，默认属性为null的字段也会处理
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);  //手动设置属性为null不处理
        //{"id":1,"courseId":2,"status":3}
        String jackson = objectMapper.writeValueAsString(lesson);
        System.out.println(jackson);
        //{"id":1,"userId":null,"courseId":2,"status":3,"weekFreq":null,"planStatus":null,"learnedSections":null,
        // "latestSectionId":null,"latestLearnTime":null,"createTime":null,"expireTime":null,"updateTime":null}
    }
}

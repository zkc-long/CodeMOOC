package com.itheima;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.learning.LearningApplication;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.service.ILearningLessonService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.*;
import java.util.stream.Collectors;

@SpringBootTest(classes = LearningApplication.class)  //包名不一致的情况下，要指定引导类(启动类)
public class MPTest {
    @Autowired
    private ILearningLessonService lessonService;

    //第一种排序写法
    @Test
    public void test1() {
        //测试用例所在的包和引导类(启动类)所在的包不一致，就会报错
        Page<LearningLesson> page = new Page<>(1, 2);  //查询第一页的两条数据
        LambdaQueryWrapper<LearningLesson> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(LearningLesson::getUserId, "2");  //查询用户id为2的数据
        wrapper.orderByDesc(LearningLesson::getLatestLearnTime);  //按照学习时间倒序排序
        lessonService.page(page, wrapper);
        System.out.println("total:" + page.getTotal());  //总记录数
        System.out.println("pages:" + page.getPages());  //总页数
        List<LearningLesson> records = page.getRecords();  //结果集
        for (LearningLesson record : records) {
            System.out.println(record);
        }
    }

    //第二种排序写法
    @Test
    public void test2() {
        //测试用例所在的包和引导类(启动类)所在的包不一致，就会报错
        Page<LearningLesson> page = new Page<>(1, 2);  //查询第一页的两条数据
        List<OrderItem> itemList = new ArrayList<>();
        OrderItem item = new OrderItem();
        item.setColumn("latest_learn_time");  //按什么字段进行排序
        item.setAsc(false);  //升序还是降序
        itemList.add(item);
        page.addOrder(itemList);


        LambdaQueryWrapper<LearningLesson> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(LearningLesson::getUserId, "2");  //查询用户id为2的数据
        //wrapper.orderByDesc(LearningLesson::getLatestLearnTime);  //按照学习时间倒序排序
        lessonService.page(page, wrapper);
        System.out.println("total:" + page.getTotal());  //总记录数
        System.out.println("pages:" + page.getPages());  //总页数
        List<LearningLesson> records = page.getRecords();  //结果集
        for (LearningLesson record : records) {
            System.out.println(record);
        }
    }

    //第三种排序写法
    @Test
    public void test3() {
        //测试用例所在的包和引导类(启动类)所在的包不一致，就会报错
        Page<LearningLesson> page = new Page<>(1, 2);  //查询第一页的两条数据
        List<OrderItem> itemList = new ArrayList<>();
        OrderItem item = new OrderItem();
        item.setColumn("latest_learn_time");  //按什么字段进行排序
        item.setAsc(false);  //升序还是降序
        itemList.add(item);
        page.addOrder(itemList);


        /*LambdaQueryWrapper<LearningLesson> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(LearningLesson::getUserId, "2");  //查询用户id为2的数据
        //wrapper.orderByDesc(LearningLesson::getLatestLearnTime);  //按照学习时间倒序排序
        lessonService.page(page, wrapper);*/

        lessonService.lambdaQuery()
                .eq(LearningLesson::getUserId, "2")
                .page(page);


        System.out.println("total:" + page.getTotal());  //总记录数
        System.out.println("pages:" + page.getPages());  //总页数
        List<LearningLesson> records = page.getRecords();  //结果集
        for (LearningLesson record : records) {
            System.out.println(record);
        }
    }

    //第四种排序写法，最终变种，天机学堂使用的就是这种写法
    @Test
    public void test4() {
        //测试用例所在的包和引导类(启动类)所在的包不一致，就会报错
//        Page<LearningLesson> page = new Page<>(1, 2);  //查询第一页的两条数据
//        List<OrderItem> itemList = new ArrayList<>();
//        OrderItem item = new OrderItem();
//        item.setColumn("latest_learn_time");  //按什么字段进行排序
//        item.setAsc(false);  //升序还是降序
//        itemList.add(item);
//        page.addOrder(itemList);


        /*LambdaQueryWrapper<LearningLesson> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(LearningLesson::getUserId, "2");  //查询用户id为2的数据
        //wrapper.orderByDesc(LearningLesson::getLatestLearnTime);  //按照学习时间倒序排序
        lessonService.page(page, wrapper);*/

//        lessonService.lambdaQuery()
//                .eq(LearningLesson::getUserId, "2")
//                .page(page);


        PageQuery query = new PageQuery();
        query.setPageNo(1);
        query.setPageSize(2);
        query.setSortBy("latest_learn_time");  //这里是前端传过来的字段
        query.setIsAsc(false);
        Page<LearningLesson> page = lessonService.lambdaQuery()
                .eq(LearningLesson::getUserId, "2")
                //如果前端没有传排序字段，则使用默认排序字段
                .page(query.toMpPage("latest_learning_time", false));


        System.out.println("total:" + page.getTotal());  //总记录数
        System.out.println("pages:" + page.getPages());  //总页数
        List<LearningLesson> records = page.getRecords();  //结果集
        for (LearningLesson record : records) {
            System.out.println(record);
        }
    }

    //stream流
    @Test
    public void test5() {
        List<LearningLesson> list = new ArrayList<>();
        LearningLesson lesson1 = new LearningLesson();
        lesson1.setId(1L);
        lesson1.setCourseId(1L);
        LearningLesson lesson2 = new LearningLesson();
        lesson2.setId(2L);
        lesson2.setCourseId(2L);

        list.add(lesson1);
        list.add(lesson2);
        //使用stream流，获取集合中所有的LearningLesson的id值

//        普通写法
//        List<Long> ids = new ArrayList<>();
//        for (LearningLesson lesson : list) {
//            ids.add(lesson.getId());
//        }
        List<Long> ids = list.stream().map(LearningLesson::getId).collect(Collectors.toList());
        Set<Long> ids2 = list.stream().map(LearningLesson::getId).collect(Collectors.toSet());
        System.out.println(ids);
        System.out.println(ids2);

        //使用stream流，对list转map，形成<id, LearningLesson>的结构

//        普通写法
//        Map<Long, LearningLesson> map = new HashMap<>();
//        for (LearningLesson lesson : list) {
//            map.put(lesson.getId(), lesson);
//        }
        Map<Long, LearningLesson> map = list.stream().collect(Collectors.toMap(LearningLesson::getId, c -> c));
        System.out.println(map);

        Map<Long, Long> longMap = list.stream().collect(Collectors.toMap(LearningLesson::getId, c -> c.getCourseId()));
        System.out.println(longMap);
    }
}

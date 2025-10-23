package com.itheima;

import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.tianji.learning.LearningApplication;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.service.IInteractionQuestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.function.Predicate;

@SpringBootTest(classes = LearningApplication.class)  //包名不一致的情况下，要指定引导类(启动类)
public class MPSelectFieldTest {

    @Autowired
    private IInteractionQuestionService questionService;

    @Test
    public void test() {
        List<InteractionQuestion> list = questionService.lambdaQuery()
                .select(InteractionQuestion.class, new Predicate<TableFieldInfo>() {
                    @Override
                    public boolean test(TableFieldInfo tableFieldInfo) {
                        //tableFieldInfo.getProperty()  获取InteractionQuestion实体类的属性名称
                        return !tableFieldInfo.getProperty().equals("description");  //指定不查询的字段
                    }
                })

                .eq(InteractionQuestion::getCourseId, "1549025085494521857")
                .eq(InteractionQuestion::getUserId, 2)
                .eq(InteractionQuestion::getSectionId, "1550383240983875586")
                .eq(InteractionQuestion::getHidden, false)
                .list();
        for (InteractionQuestion interactionQuestion : list) {
            System.out.println(interactionQuestion);
        }
    }
}

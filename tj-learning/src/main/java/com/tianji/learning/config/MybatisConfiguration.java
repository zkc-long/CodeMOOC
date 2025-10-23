package com.tianji.learning.config;

import com.baomidou.mybatisplus.extension.plugins.handler.TableNameHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameInnerInterceptor;
import com.tianji.learning.utils.TableInfoContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class MybatisConfiguration {

    //声明动态表名的拦截器插件，如果对point_board做CRUD操作时，会被该拦截器动态替换为TableInfoContext.getInfo()
    @Bean
    public DynamicTableNameInnerInterceptor dynamicTableNameInnerInterceptor() {
        //1.准备一个Map，用于存储TableNameHandler
        Map<String, TableNameHandler> map = new HashMap<>(1);

        //2.处理points_board表的动态表名
        //存入一个TableNameHandler，用来替换points_board表名称
        //替换方式，就是从TableInfoContext中读取保存好的动态表名
        map.put("points_board", (sql, tableName) ->
                TableInfoContext.getInfo() == null ? tableName : TableInfoContext.getInfo());

        //3.处理points_record表的动态表名
        map.put("points_record", (sql, tableName) ->
                TableInfoContext.getInfo() == null ? tableName : TableInfoContext.getInfo());

        return new DynamicTableNameInnerInterceptor(map);
    }
}
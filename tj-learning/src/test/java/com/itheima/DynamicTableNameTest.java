package com.itheima;

import com.tianji.learning.LearningApplication;
import com.tianji.learning.domain.po.PointsBoard;
import com.tianji.learning.service.IPointsBoardService;
import com.tianji.learning.utils.TableInfoContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(classes = LearningApplication.class)
public class DynamicTableNameTest {

    @Autowired
    IPointsBoardService pointsBoardService;

    @Test
    public void test() {
        TableInfoContext.setInfo("points_board_13");  //新表名
        PointsBoard board = new PointsBoard();
        board.setId(1L);
        board.setUserId(2L);
        board.setPoints(100);
        //board.setRank(11);  //由于动态表名插件，会向points_board_13插入数据，但是points_board_13表中没有该字段，会报错
        pointsBoardService.save(board);  //@TableName("points_board")
    }

    @Test
    public void test1() {
        //操作的还是旧表名points_board
        PointsBoard board = new PointsBoard();
        board.setId(1L);
        board.setUserId(2L);
        board.setPoints(100);
        board.setRank(11);
        board.setSeason(1);
        pointsBoardService.save(board);  //@TableName("points_board")
    }
}

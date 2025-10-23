package com.tianji.learning.constants;

public interface RedisConstants {

    /**
     * 签到记录的key的前缀，完整格式：sign:uid:用户id:年月，示例：sign:uid:110:202301
     */
    String SIGN_RECORD_KEY_PREFIX = "sign:uid:";

    /**
     * 积分排行榜的key的前缀，完整格式：boards:年月，示例：boards:202301
     */
    String POINTS_BOARD_KEY_PREFIX = "boards:";
}

package com.tianji.learning.service;

import com.tianji.learning.domain.vo.SignResultVO;

public interface ISignRecordService {

    /**
     * 签到
     * @return 签到结果
     */
    SignResultVO addSignRecords();

    /**
     * 查询签到记录
     * @return 签到记录
     */
    Byte[] querySignRecords();
}

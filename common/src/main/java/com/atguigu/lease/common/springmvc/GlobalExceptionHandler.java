package com.atguigu.lease.common.springmvc;

import com.atguigu.lease.common.result.Result;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * @author Zenia
 * @date 2025/9/24 13:28
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    //定义各种异常处理的方法

    @ExceptionHandler(Exception.class)
    public Result handleException(Exception e) {
        //记录日志
        e.printStackTrace();
        return Result.fail();
    }


}

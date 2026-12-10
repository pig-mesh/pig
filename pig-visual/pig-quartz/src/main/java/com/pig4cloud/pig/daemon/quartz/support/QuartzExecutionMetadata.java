package com.pig4cloud.pig.daemon.quartz.support;

import java.util.Date;

/** 一次调度的计划时间和稳定标识，供日志与重复触发保护使用。 */
public record QuartzExecutionMetadata(Date scheduledFireTime, String fireInstanceId) {
}

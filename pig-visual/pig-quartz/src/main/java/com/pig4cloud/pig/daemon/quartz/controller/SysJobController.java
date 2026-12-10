/*
 *    Copyright (c) 2018-2026, lengleng All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 * this list of conditions and the following disclaimer.
 * Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 * Neither the name of the pig4cloud.com developer nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 * Author: lengleng (wangiegie@gmail.com)
 */

package com.pig4cloud.pig.daemon.quartz.controller;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.kagkarlsson.scheduler.exceptions.TaskInstanceCurrentlyExecutingException;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pig4cloud.pig.common.core.util.R;
import com.pig4cloud.pig.common.excel.annotation.ResponseExcel;
import com.pig4cloud.pig.common.log.annotation.SysLog;
import com.pig4cloud.pig.common.security.annotation.HasPermission;
import com.pig4cloud.pig.common.security.util.SecurityUtils;
import com.pig4cloud.pig.daemon.quartz.constants.JobTypeQuartzEnum;
import com.pig4cloud.pig.daemon.quartz.constants.PigQuartzEnum;
import com.pig4cloud.pig.daemon.quartz.entity.SysJob;
import com.pig4cloud.pig.daemon.quartz.entity.SysJobLog;
import com.pig4cloud.pig.daemon.quartz.service.SysJobLogService;
import com.pig4cloud.pig.daemon.quartz.service.SysJobService;
import com.pig4cloud.pig.daemon.quartz.util.RestTaskUrlValidator;
import com.pig4cloud.pig.daemon.quartz.service.JobSchedules;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import org.quartz.CronExpression;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * @author frwcloud
 * @date 2019-01-27 10:04:42
 * <p>
 * 定时任务管理
 */
@RestController
@AllArgsConstructor
@RequestMapping("/sys-job")
@Tag(description = "sys-job", name = "定时任务")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class SysJobController {

	private final SysJobService sysJobService;

	private final SysJobLogService sysJobLogService;

	private final JobSchedules schedules;

	private final RestTaskUrlValidator restTaskUrlValidator;

	/**
	 * 定时任务分页查询
	 * @param page 分页对象
	 * @param sysJob 定时任务调度表
	 * @return
	 */
	@GetMapping("/page")
	@Operation(description = "分页定时业务查询")
	public R getSysJobPage(Page page, SysJob sysJob) {
		LambdaQueryWrapper<SysJob> wrapper = Wrappers.<SysJob>lambdaQuery()
			.like(StrUtil.isNotBlank(sysJob.getJobName()), SysJob::getJobName, sysJob.getJobName())
			.like(StrUtil.isNotBlank(sysJob.getJobGroup()), SysJob::getJobGroup, sysJob.getJobGroup())
			.eq(StrUtil.isNotBlank(sysJob.getJobStatus()), SysJob::getJobStatus, sysJob.getJobStatus())
			.eq(StrUtil.isNotBlank(sysJob.getJobExecuteStatus()), SysJob::getJobExecuteStatus,
					sysJob.getJobExecuteStatus());
		return R.ok(sysJobService.page(page, wrapper));
	}

	/**
	 * 校验任务
	 * @param field 字段
	 * @param sysJob sys 作业
	 * @return {@link R }
	 */
	@GetMapping("/validate")
	@Operation(description = "检查定时任务")
	public R validate(String field, SysJob sysJob) {
		return sysJobService.checkJob(field, sysJob);
	}

	/**
	 * 通过id查询定时任务
	 * @param id id
	 * @return R
	 */
	@GetMapping("/{id}")
	@Operation(description = "唯一标识查询定时任务")
	public R getById(@PathVariable("id") Long id) {
		return R.ok(sysJobService.getById(id));
	}

	/**
	 * 新增定时任务
	 * @param sysJob 定时任务调度表
	 * @return R
	 */
	@SysLog("新增定时任务")
	@PostMapping
	@HasPermission("job_sys_job_add")
	@Operation(description = "新增定时任务")
	public R save(@RequestBody SysJob sysJob) {
		if (!isRestTaskUrlAllowed(sysJob)) {
			return R.failed("REST任务地址未配置白名单或不在白名单中");
		}
		if (StrUtil.isBlank(sysJob.getCronExpression()) || !CronExpression.isValidExpression(sysJob.getCronExpression())) {
			return R.failed("无效的 Cron 表达式");
		}
		sysJob.setJobStatus(PigQuartzEnum.JOB_STATUS_RELEASE.getType());
		sysJob.setCreateBy(SecurityUtils.getUser().getUsername());
		return R.ok(sysJobService.save(sysJob));
	}

	/**
	 * 修改定时任务
	 * @param sysJob 定时任务调度表
	 * @return R
	 */
	@SysLog("修改定时任务")
	@Transactional
	@PutMapping
	@HasPermission("job_sys_job_edit")
	@Operation(description = "修改定时任务")
	public R updateById(@RequestBody SysJob sysJob) {
		if (!isRestTaskUrlAllowed(sysJob)) {
			return R.failed("REST任务地址未配置白名单或不在白名单中");
		}
		SysJob current = schedules.lock(sysJob.getJobId());
		if (current == null || JobSchedules.isRunning(current)) {
			return R.failed("请先暂停任务再修改");
		}
		if (StrUtil.isBlank(sysJob.getCronExpression()) || !CronExpression.isValidExpression(sysJob.getCronExpression())) {
			return R.failed("无效的 Cron 表达式");
		}
		sysJob.setJobStatus(current.getJobStatus());
		sysJob.setUpdateBy(SecurityUtils.getUser().getUsername());
		return R.ok(sysJobService.updateById(sysJob));
	}

	/**
	 * 通过id删除定时任务
	 * @param id id
	 * @return R
	 */
	@SysLog("删除定时任务")
	@Transactional
	@DeleteMapping("/{id}")
	@HasPermission("job_sys_job_del")
	@Operation(description = "唯一标识查询定时任务，暂停任务才能删除")
	public R removeById(@PathVariable Long id) {
		SysJob job = schedules.lock(id);
		if (job == null || JobSchedules.isRunning(job)) {
			return R.failed("请先暂停任务再删除");
		}
		schedules.cancel(JobSchedules.MANUAL, id);
		schedules.cancel(JobSchedules.RECURRING, id);
		return R.ok(sysJobService.removeById(id));
	}

	/**
	 * 暂停全部定时任务
	 * @return
	 */
	@SysLog("暂停全部定时任务")
	@PostMapping("/shutdown-jobs")
	@HasPermission("job_sys_job_shutdown_job")
	@Operation(description = "暂停全部定时任务")
	public R shutdownJobs() {
		schedules.changeAll(false);
		return R.ok();
	}

	/**
	 * 启动全部定时任务
	 * @return
	 */
	@SysLog("启动全部定时任务")
	@PostMapping("/start-jobs")
	@HasPermission("job_sys_job_start_job")
	@Operation(description = "启动全部定时任务")
	public R startJobs() {
		schedules.changeAll(true);
		return R.ok();
	}

	/**
	 * 刷新全部定时任务
	 * @return
	 */
	@SysLog("刷新全部定时任务")
	@PostMapping("/refresh-jobs")
	@HasPermission("job_sys_job_refresh_job")
	@Operation(description = "刷新全部定时任务")
	public R refreshJobs() {
		schedules.restoreRunning();
		return R.ok();
	}

	/**
	 * 启动定时任务
	 * @param jobId
	 * @return
	 */
	@SysLog("启动定时任务")
	@Transactional
	@PostMapping("/start-job/{id}")
	@HasPermission("job_sys_job_start_job")
	@Operation(description = "启动定时任务")
	public R startJob(@PathVariable("id") Long jobId) {
		SysJob job = schedules.lock(jobId);
		if (job == null) {
			return R.failed("任务不存在");
		}
		return schedules.setRunning(job, true) ? R.ok() : R.failed("Cron 表达式无效或没有下一次执行时间");
	}

	/**
	 * 启动定时任务
	 * @param jobId
	 * @return
	 */
	@SysLog("立刻执行定时任务")
	@Transactional
	@PostMapping("/run-job/{id}")
	@HasPermission("job_sys_job_run_job")
	@Operation(description = "立刻执行定时任务")
	public R runJob(@PathVariable("id") Long jobId) {
		if (schedules.lock(jobId) == null) {
			return R.failed("任务不存在");
		}
		return schedules.runOnce(jobId) ? R.ok() : R.failed("任务已提交执行");
	}

	/**
	 * 暂停定时任务
	 * @return
	 */
	@SysLog("暂停定时任务")
	@Transactional
	@PostMapping("/shutdown-job/{id}")
	@HasPermission("job_sys_job_shutdown_job")
	@Operation(description = "暂停定时任务")
	public R shutdownJob(@PathVariable("id") Long id) {
		SysJob job = schedules.lock(id);
		if (job == null) {
			return R.failed("任务不存在");
		}
		schedules.setRunning(job, false);
		return R.ok();
	}

	/**
	 * 唯一标识查询定时执行日志
	 * @return
	 */
	@GetMapping("/job-log")
	@Operation(description = "唯一标识查询定时执行日志")
	public R getJobLog(Page page, SysJobLog sysJobLog) {
		return R.ok(sysJobLogService.page(page, Wrappers.query(sysJobLog)));
	}

	/**
	 * 检验任务名称和任务组联合是否唯一
	 * @return
	 */
	@GetMapping("/is-valid-task-name")
	@Operation(description = "检验任务名称和任务组联合是否唯一")
	public R isValidTaskName(@RequestParam String jobName, @RequestParam String jobGroup) {
		return this.sysJobService
			.count(Wrappers.query(SysJob.builder().jobName(jobName).jobGroup(jobGroup).build())) > 0
					? R.failed("任务重复，请检查此组内是否已包含同名任务") : R.ok();
	}

	/**
	 * 导出任务
	 * @param sysJob
	 * @return
	 */
	@ResponseExcel
	@GetMapping("/export")
	@Operation(description = "导出任务")
	public List<SysJob> export(SysJob sysJob) {
		return sysJobService.list(Wrappers.query(sysJob));
	}

	@ExceptionHandler(TaskInstanceCurrentlyExecutingException.class)
	public R<?> jobIsExecuting() {
		return R.failed("任务正在执行，请在执行结束后再操作");
	}

	private boolean isRestTaskUrlAllowed(SysJob sysJob) {
		return !JobTypeQuartzEnum.REST.getType().equals(sysJob.getJobType())
				|| restTaskUrlValidator.isAllowed(sysJob.getExecutePath());
	}

}

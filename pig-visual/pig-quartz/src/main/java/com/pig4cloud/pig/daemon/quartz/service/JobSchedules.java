package com.pig4cloud.pig.daemon.quartz.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.exceptions.TaskInstanceCurrentlyExecutingException;
import com.github.kagkarlsson.scheduler.exceptions.TaskInstanceNotFoundException;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.pig4cloud.pig.daemon.quartz.constants.PigQuartzEnum;
import com.pig4cloud.pig.daemon.quartz.entity.SysJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@Service
@Slf4j
@RequiredArgsConstructor
public class JobSchedules {

	public static final String RECURRING = "pig-job";

	public static final String MANUAL = "pig-job-manual";

	private final Scheduler scheduler;

	private final SysJobService jobs;

	public static boolean isRunning(SysJob job) {
		return job != null && PigQuartzEnum.JOB_STATUS_RUNNING.getType().equals(job.getJobStatus());
	}

	public static Instant nextTime(SysJob job, Instant after) {
		try {
			Date next = new CronExpression(job.getCronExpression()).getNextValidTimeAfter(Date.from(after));
			return next == null ? null : next.toInstant();
		}
		catch (ParseException ex) {
			throw new IllegalArgumentException("无效的 Cron 表达式：" + job.getCronExpression(), ex);
		}
	}

	public static boolean shouldFire(SysJob job, Instant scheduled, Instant now) {
		return !PigQuartzEnum.MISFIRE_DO_NOTHING.getType().equals(job.getMisfirePolicy())
				|| !scheduled.isBefore(now.minusSeconds(60));
	}

	public static Instant afterExecution(SysJob job, Instant scheduled, Instant completed) {
		return nextTime(job, PigQuartzEnum.MISFIRE_IGNORE_MISFIRES.getType().equals(job.getMisfirePolicy())
				? scheduled : completed);
	}

	public SysJob lock(long id) {
		return jobs.getOne(Wrappers.<SysJob>lambdaQuery().eq(SysJob::getJobId, id).last("FOR UPDATE"));
	}

	private List<SysJob> withStatus(String status) {
		return jobs.list(Wrappers.<SysJob>lambdaQuery().eq(SysJob::getJobStatus, status)
			.orderByAsc(SysJob::getJobId).last("FOR UPDATE"));
	}

	@Transactional
	public void restoreRunning() {
		for (SysJob job : withStatus(PigQuartzEnum.JOB_STATUS_RUNNING.getType())) {
			if (!setRunning(job, true)) {
				log.warn("定时任务 {} 的 Cron 无效或已到期，已暂停", job.getJobId());
				setRunning(job, false);
			}
		}
	}

	@Transactional
	public void changeAll(boolean running) {
		String from = running ? PigQuartzEnum.JOB_STATUS_NOT_RUNNING.getType() : PigQuartzEnum.JOB_STATUS_RUNNING.getType();
		for (SysJob job : withStatus(from)) {
			setRunning(job, running);
		}
	}

	public boolean setRunning(SysJob job, boolean running) {
		if (!running) {
			try {
				cancel(RECURRING, job.getJobId());
			}
			catch (TaskInstanceCurrentlyExecutingException ignored) {
				// 已领取的任务由完成回调读取暂停状态并移除。
			}
			updateScheduleState(job, null);
			return true;
		}
		if (StrUtil.isBlank(job.getCronExpression()) || !CronExpression.isValidExpression(job.getCronExpression())) {
			return false;
		}
		TaskInstance<Void> instance = new TaskInstance<>(RECURRING, job.getJobId().toString());
		Instant next = scheduler.getScheduledExecution(instance)
			.map(ScheduledExecution::getExecutionTime)
			.orElse(null);
		if (next == null) {
			next = nextTime(job, Instant.now());
			if (next == null) {
				return false;
			}
			scheduler.scheduleIfNotExists(instance, next);
		}
		updateScheduleState(job, next);
		return true;
	}

	@Transactional
	public void completeRecurring(long id, SysJob original, Instant scheduled, ExecutionComplete completed,
			ExecutionOperations<Void> operations) {
		SysJob current = lock(id);
		if (!isRunning(current)) {
			operations.remove();
			return;
		}
		Instant done = completed.getTimeDone();
		boolean sameSchedule = isRunning(original)
				&& Objects.equals(original.getCronExpression(), current.getCronExpression())
				&& Objects.equals(original.getMisfirePolicy(), current.getMisfirePolicy());
		Instant next = sameSchedule ? afterExecution(current, scheduled, done) : nextTime(current, done);
		if (next == null) {
			operations.remove();
		}
		else {
			operations.reschedule(completed, next);
		}
		updateScheduleState(current, next);
	}

	private void updateScheduleState(SysJob job, Instant next) {
		String status = next == null ? PigQuartzEnum.JOB_STATUS_NOT_RUNNING.getType()
				: PigQuartzEnum.JOB_STATUS_RUNNING.getType();
		LocalDateTime nextTime = next == null ? null : LocalDateTime.ofInstant(next, ZoneId.systemDefault());
		if (!status.equals(job.getJobStatus()) || !Objects.equals(nextTime, job.getNextTime())) {
			jobs.update(Wrappers.<SysJob>lambdaUpdate()
				.eq(SysJob::getJobId, job.getJobId())
				.set(SysJob::getJobStatus, status)
				.set(SysJob::getNextTime, nextTime));
		}
	}

	public void cancel(String name, Long id) {
		TaskInstance<Void> instance = new TaskInstance<>(name, id.toString());
		try {
			scheduler.cancel(instance);
		}
		catch (TaskInstanceNotFoundException ignored) {
			// 任务尚未注册，或一次性任务已经执行完毕。
		}
	}

	public boolean runOnce(Long id) {
		return scheduler.scheduleIfNotExists(new TaskInstance<Void>(MANUAL, id.toString()), Instant.now());
	}

}

package com.pig4cloud.pig.daemon.quartz.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.exceptions.TaskInstanceCurrentlyExecutingException;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.pig4cloud.pig.daemon.quartz.entity.SysJob;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JobSchedulesTests {

	@Test
	void preservesQuartzSundayAndOptionalYear() {
		ZoneId zone = ZoneId.systemDefault();
		SysJob job = SysJob.builder().cronExpression("0 0 0 ? * 1 2026").build();
		Instant saturday = LocalDateTime.of(2026, 12, 5, 12, 0).atZone(zone).toInstant();
		assertThat(JobSchedules.nextTime(job, saturday))
			.isEqualTo(LocalDateTime.of(2026, 12, 6, 0, 0).atZone(zone).toInstant());
	}

	@Test
	void preservesSkipCatchUpAndFireOncePolicies() {
		Instant scheduled = Instant.parse("2026-12-01T00:00:00Z");
		Instant now = scheduled.plusSeconds(180);
		SysJob job = SysJob.builder().cronExpression("0 * * * * ?").misfirePolicy("3").build();
		assertThat(JobSchedules.shouldFire(job, scheduled, now)).isFalse();
		assertThat(JobSchedules.afterExecution(job, scheduled, now)).isEqualTo(now.plusSeconds(60));
		job.setMisfirePolicy("1");
		assertThat(JobSchedules.shouldFire(job, scheduled, now)).isTrue();
		assertThat(JobSchedules.afterExecution(job, scheduled, now)).isEqualTo(scheduled.plusSeconds(60));
		job.setMisfirePolicy("2");
		assertThat(JobSchedules.shouldFire(job, scheduled, now)).isTrue();
		assertThat(JobSchedules.afterExecution(job, scheduled, now)).isEqualTo(now.plusSeconds(60));
	}

	@Test
	void pausesAClaimedJobAndRemovesItsQueueEntryOnCompletion() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "job"), SysJob.class);
		Scheduler scheduler = mock(Scheduler.class);
		SysJobService jobs = mock(SysJobService.class);
		JobSchedules schedules = new JobSchedules(scheduler, jobs);
		SysJob job = SysJob.builder().jobId(10L).jobStatus("2").cronExpression("0 * * * * ?").build();
		doThrow(new TaskInstanceCurrentlyExecutingException(JobSchedules.RECURRING, "10"))
			.when(scheduler).cancel(any(TaskInstance.class));

		assertThat(schedules.setRunning(job, false)).isTrue();
		verify(jobs).update(any(Wrapper.class));

		when(jobs.getOne(any(Wrapper.class))).thenReturn(SysJob.builder().jobId(10L).jobStatus("3").build());
		@SuppressWarnings("unchecked")
		ExecutionOperations<Void> operations = mock(ExecutionOperations.class);
		schedules.completeRecurring(10L, job, Instant.now(), mock(ExecutionComplete.class), operations);
		verify(operations).remove();
	}

	@Test
	void refusesToStartAnExpiredCronWithoutAQueuedExecution() {
		Scheduler scheduler = mock(Scheduler.class);
		when(scheduler.getScheduledExecution(any())).thenReturn(Optional.empty());
		SysJobService jobs = mock(SysJobService.class);
		JobSchedules schedules = new JobSchedules(scheduler, jobs);
		SysJob job = SysJob.builder().jobId(10L).jobStatus("3").cronExpression("0 0 0 1 1 ? 2001").build();

		assertThat(schedules.setRunning(job, true)).isFalse();
		verifyNoInteractions(jobs);
	}

}

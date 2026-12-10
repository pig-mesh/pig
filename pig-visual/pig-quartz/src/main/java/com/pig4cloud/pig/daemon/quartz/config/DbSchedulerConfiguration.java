package com.pig4cloud.pig.daemon.quartz.config;

import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.SchedulerName;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.pig4cloud.pig.daemon.quartz.entity.SysJob;
import com.pig4cloud.pig.daemon.quartz.service.JobSchedules;
import com.pig4cloud.pig.daemon.quartz.service.SysJobService;
import com.pig4cloud.pig.daemon.quartz.util.TaskInvokUtil;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(QuartzProtectionProperties.class)
public class DbSchedulerConfiguration {

	@Bean
	Task<Void> recurringJob(SysJobService jobs, TaskInvokUtil executor, @Lazy JobSchedules schedules) {
		return Tasks.custom(JobSchedules.RECURRING, Void.class)
			.onDeadExecution(DbSchedulerConfiguration::restoreClaim)
			.execute((instance, context) -> {
				long id = Long.parseLong(instance.getId());
				SysJob job = jobs.getById(id);
				Instant scheduled = context.getExecution().getExecutionTime();
				if (JobSchedules.isRunning(job) && JobSchedules.shouldFire(job, scheduled, Instant.now())) {
					executor.execute(job, scheduled, false);
				}
				return (completed, operations) -> schedules.completeRecurring(id, job, scheduled, completed, operations);
			});
	}

	@Bean
	Task<Void> manualJob(SysJobService jobs, TaskInvokUtil executor) {
		return Tasks.oneTime(JobSchedules.MANUAL)
			.onDeadExecution(DbSchedulerConfiguration::restoreClaim)
			.execute((instance, context) -> {
				SysJob job = jobs.getById(Long.valueOf(instance.getId()));
				if (job != null) {
					executor.execute(job, context.getExecution().getExecutionTime(), true);
				}
			});
	}

	private static void restoreClaim(ExecutionComplete completed, ExecutionOperations<Void> operations) {
		// 保留计划触发时间，恢复后继续使用同一次触发的去重键和错失执行策略。
		operations.reschedule(completed, completed.getExecution().getExecutionTime());
	}

	@Bean(destroyMethod = "stop")
	Scheduler jobScheduler(DataSource dataSource, @Qualifier("recurringJob") Task<Void> recurring,
			@Qualifier("manualJob") Task<Void> manual) {
		return Scheduler.create(new TransactionAwareDataSourceProxy(dataSource), recurring, manual)
			.tableName("pig_job_scheduled_tasks")
			.schedulerName(new SchedulerName.Fixed(UUID.randomUUID().toString()))
			.threads(3)
			.pollingInterval(Duration.ofSeconds(1))
			.alwaysPersistTimestampInUTC()
			.build();
	}

	@Bean
	SmartInitializingSingleton startJobScheduler(JobSchedules schedules, Scheduler scheduler) {
		return () -> {
			schedules.restoreRunning();
			scheduler.start();
		};
	}

}

package com.pig4cloud.pig.daemon.quartz.controller;

import com.pig4cloud.pig.common.core.util.R;
import com.pig4cloud.pig.daemon.quartz.constants.JobTypeQuartzEnum;
import com.pig4cloud.pig.daemon.quartz.entity.SysJob;
import com.pig4cloud.pig.daemon.quartz.service.SysJobLogService;
import com.pig4cloud.pig.daemon.quartz.service.SysJobService;
import com.pig4cloud.pig.daemon.quartz.util.RestTaskUrlValidator;
import com.pig4cloud.pig.daemon.quartz.service.JobSchedules;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SysJobControllerTests {

	private final SysJobService sysJobService = mock(SysJobService.class);

	private final SysJobLogService sysJobLogService = mock(SysJobLogService.class);

	private final JobSchedules schedules = mock(JobSchedules.class);

	private final RestTaskUrlValidator validator = mock(RestTaskUrlValidator.class);

	private final SysJobController controller = new SysJobController(sysJobService, sysJobLogService, schedules, validator);

	@Test
	void rejectsRestTaskBeforeSaving() {
		SysJob sysJob = restJob();
		when(validator.isAllowed(sysJob.getExecutePath())).thenReturn(false);

		R result = controller.save(sysJob);

		assertThat(result.isOk()).isFalse();
		assertThat(result.getMsg()).isEqualTo("REST任务地址未配置白名单或不在白名单中");
		verifyNoInteractions(schedules, sysJobService);
	}

	@Test
	void rejectsRestTaskBeforeUpdating() {
		SysJob sysJob = restJob();
		when(validator.isAllowed(sysJob.getExecutePath())).thenReturn(false);

		R result = controller.updateById(sysJob);

		assertThat(result.isOk()).isFalse();
		assertThat(result.getMsg()).isEqualTo("REST任务地址未配置白名单或不在白名单中");
		verifyNoInteractions(schedules, sysJobService);
	}

	private SysJob restJob() {
		return SysJob.builder()
			.jobId(1L)
			.jobType(JobTypeQuartzEnum.REST.getType())
			.executePath("http://127.0.0.1/internal")
			.build();
	}

}

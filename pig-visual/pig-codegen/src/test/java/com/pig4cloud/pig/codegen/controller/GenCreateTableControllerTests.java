package com.pig4cloud.pig.codegen.controller;

import com.pig4cloud.pig.codegen.service.GenCreateTableService;
import com.pig4cloud.pig.codegen.util.vo.GenCreateTableColumnVO;
import com.pig4cloud.pig.codegen.util.vo.GenCreateTableVO;

import java.util.List;
import com.pig4cloud.pig.common.core.util.R;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class GenCreateTableControllerTests {

	@Test
	void rejectsInjectedTableNameBeforeCreatingTable() {
		GenCreateTableService service = mock(GenCreateTableService.class);
		GenCreateTableController controller = new GenCreateTableController(service);
		GenCreateTableVO request = new GenCreateTableVO();
		request.setDsName("master");
		request.setTableName("sys_user WHERE 1=EXTRACTVALUE(1,CONCAT(0x7e,user(),0x7e))#");

		R result = controller.save(request);

		assertThat(result.isOk()).isFalse();
		assertThat(result.getMsg()).isEqualTo("非法内容");
		verifyNoInteractions(service);
	}

	@Test
	void rejectsInjectedColumnNameBeforeCreatingTable() {
		GenCreateTableService service = mock(GenCreateTableService.class);
		GenCreateTableController controller = new GenCreateTableController(service);
		GenCreateTableVO request = new GenCreateTableVO();
		request.setDsName("master");
		request.setTableName("sys_user");
		GenCreateTableColumnVO column = new GenCreateTableColumnVO();
		column.setName("x int) SELECT SLEEP(5)#");
		column.setType("int");
		request.setColumnInfo(List.of(column));

		R result = controller.save(request);

		assertThat(result.isOk()).isFalse();
		assertThat(result.getMsg()).isEqualTo("非法内容");
		verifyNoInteractions(service);
	}

	@Test
	void rejectsConstraintKeywordInColumnTypeBeforeCreatingTable() {
		GenCreateTableService service = mock(GenCreateTableService.class);
		GenCreateTableController controller = new GenCreateTableController(service);
		GenCreateTableVO request = new GenCreateTableVO();
		request.setDsName("master");
		request.setTableName("sys_user");
		GenCreateTableColumnVO column = new GenCreateTableColumnVO();
		column.setName("user_name");
		column.setType("int8 UNIQUE");
		request.setColumnInfo(List.of(column));

		R result = controller.save(request);

		assertThat(result.isOk()).isFalse();
		assertThat(result.getMsg()).isEqualTo("非法内容");
		verifyNoInteractions(service);
	}

	@Test
	void rejectsInjectedColumnTypeBeforeCreatingTable() {
		GenCreateTableService service = mock(GenCreateTableService.class);
		GenCreateTableController controller = new GenCreateTableController(service);
		GenCreateTableVO request = new GenCreateTableVO();
		request.setDsName("master");
		request.setTableName("sys_user");
		GenCreateTableColumnVO column = new GenCreateTableColumnVO();
		column.setName("user_name");
		column.setType("int); SELECT SLEEP(5)#");
		request.setColumnInfo(List.of(column));

		R result = controller.save(request);

		assertThat(result.isOk()).isFalse();
		assertThat(result.getMsg()).isEqualTo("非法内容");
		verifyNoInteractions(service);
	}

}

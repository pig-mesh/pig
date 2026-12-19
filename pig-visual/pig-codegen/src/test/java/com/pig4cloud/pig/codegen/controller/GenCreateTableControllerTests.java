package com.pig4cloud.pig.codegen.controller;

import com.pig4cloud.pig.codegen.entity.GenCreateTable;
import com.pig4cloud.pig.codegen.service.GenCreateTableService;
import com.pig4cloud.pig.codegen.util.AnylineDataSourceHelper;
import com.pig4cloud.pig.codegen.util.vo.GenCreateTableColumnVO;
import com.pig4cloud.pig.codegen.util.vo.GenCreateTableVO;
import com.pig4cloud.pig.common.core.util.R;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockMakers;
import org.mockito.MockedStatic;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import static org.mockito.Mockito.verifyNoInteractions;

class GenCreateTableControllerTests {

	private final GenCreateTableService service = mock(GenCreateTableService.class);

	private final GenCreateTableController controller = new GenCreateTableController(service);

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "a.field", "two words", "9name" })
	void rejectsInvalidSecondColumnBeforeSelectingDataSource(String name) {
		try (var dataSource = mockDataSource()) {
			GenCreateTableVO request = request(name);
			assertThat(controller.save(request).isOk()).isFalse();
			request.setColumnInfo(List.of());
			assertThat(controller.save(request).isOk()).isFalse();
			dataSource.verifyNoInteractions();
			verifyNoInteractions(service);
		}
	}

	@Test
	void createsTableAndSavesValidConfiguration() {
		GenCreateTableVO request = request("_item2");
		try (var dataSource = mockDataSource()) {
			dataSource.when(() -> AnylineDataSourceHelper.run(eq("master"), any(Runnable.class))).thenAnswer(call -> {
				call.getArgument(1, Runnable.class).run();
				return null;
			});
			when(service.saveOrUpdate(any(GenCreateTable.class))).thenReturn(true);
			assertThat(controller.save(request).isOk()).isTrue();
			verify(service).createTable(request);
			verify(service).saveOrUpdate(any(GenCreateTable.class));
		}
	}

	private MockedStatic<AnylineDataSourceHelper> mockDataSource() {
		return mockStatic(AnylineDataSourceHelper.class, withSettings().mockMaker(MockMakers.INLINE));
	}

	private GenCreateTableVO request(String name) {
		GenCreateTableColumnVO id = new GenCreateTableColumnVO();
		id.setName("id");
		GenCreateTableColumnVO item = new GenCreateTableColumnVO();
		item.setName(name);
		GenCreateTableVO request = new GenCreateTableVO();
		request.setDsName("master");
		request.setTableName("demo_order2");
		request.setColumnInfo(List.of(id, item));
		return request;
	}

	@Test
	void rejectsInjectedTableNameBeforeCreatingTable() {
		GenCreateTableVO request = request("item");
		request.setTableName("sys_user WHERE 1=EXTRACTVALUE(1,CONCAT(0x7e,user(),0x7e))#");

		R result = controller.save(request);

		assertThat(result.isOk()).isFalse();
		assertThat(result.getMsg()).isEqualTo("非法内容");
		verifyNoInteractions(service);
	}

}

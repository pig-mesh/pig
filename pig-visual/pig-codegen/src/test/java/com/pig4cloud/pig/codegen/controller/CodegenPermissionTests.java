package com.pig4cloud.pig.codegen.controller;

import cn.smallbun.screw.boot.config.Screw;
import com.pig4cloud.pig.codegen.service.GenCreateTableService;
import com.pig4cloud.pig.codegen.service.GenDatasourceConfService;
import com.pig4cloud.pig.codegen.service.GenFieldTypeService;
import com.pig4cloud.pig.codegen.service.GenGroupService;
import com.pig4cloud.pig.codegen.service.GenTableColumnService;
import com.pig4cloud.pig.codegen.service.GenTableService;
import com.pig4cloud.pig.codegen.service.GenTemplateGroupService;
import com.pig4cloud.pig.codegen.service.GenTemplateService;
import com.pig4cloud.pig.codegen.service.GeneratorService;
import com.pig4cloud.pig.common.security.component.PermissionService;
import com.pig4cloud.pig.common.sentinel.handle.GlobalBizExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.annotation.AnnotationTemplateExpressionDefaults;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig
@MockitoBean(types = { GenDatasourceConfService.class, Screw.class, GenTableService.class, GenTableColumnService.class,
		GenCreateTableService.class, GenFieldTypeService.class, GenGroupService.class, GenTemplateService.class,
		GenTemplateGroupService.class, GeneratorService.class })
class CodegenPermissionTests {

	@Configuration(proxyBeanMethods = false)
	@EnableWebMvc
	@EnableMethodSecurity
	@Import({ GenDsConfController.class, GenTableController.class, GenCreateTableController.class,
			GenFieldTypeController.class, GenGroupController.class, GenTemplateController.class,
			GenTemplateGroupController.class, GeneratorController.class, GlobalBizExceptionHandler.class,
			AnnotationTemplateExpressionDefaults.class })
	static class Config {

		@Bean
		PermissionService pms() {
			return new PermissionService();
		}

	}

	private MockMvc mvc;

	@BeforeEach
	void setUp(WebApplicationContext context) {
		mvc = MockMvcBuilders.webAppContextSetup(context).build();
	}

	@AfterEach
	void clearAuthentication() {
		SecurityContextHolder.clearContext();
	}

	@ParameterizedTest
	@CsvSource(textBlock = """
			GET, /dsconf/page, ''
			GET, /dsconf/list, ''
			GET, /dsconf/parser-plugins, ''
			GET, /dsconf/1, ''
			POST, /dsconf, {}
			PUT, /dsconf, {}
			DELETE, /dsconf, [1]
			GET, /dsconf/doc?dsName=master, ''
			GET, /table/page, ''
			GET, /table/1, ''
			GET, /table/list/master, ''
			GET, /table/master/demo, ''
			GET, /table/column/master/demo, ''
			GET, /table/ddl/master/demo, ''
			GET, /table/sync/master/demo, ''
			PUT, /table, {}
			PUT, /table/field/master/demo, []
			GET, /table/export?dsName=master, ''
			GET, /generator/preview?tableId=1, ''
			GET, /generator/download?tableIds=1, ''
			GET, /generator/code?tableIds=1, ''
			GET, /generator/check-path?path=demo, ''
			GET, /fieldtype/page, ''
			GET, /fieldtype/list, ''
			GET, /fieldtype/details/1, ''
			GET, /fieldtype/details, ''
			POST, /fieldtype, {}
			PUT, /fieldtype, {}
			DELETE, /fieldtype, [1]
			GET, /fieldtype/export, ''
			GET, /create-table/page, ''
			GET, /create-table/1, ''
			GET, /create-table/list, ''
			POST, /create-table, {}
			PUT, /create-table, {}
			DELETE, /create-table/1, ''
			DELETE, /create-table, [1]
			GET, /group/page, ''
			GET, /group/1, ''
			GET, /group/list, ''
			POST, /group, {}
			PUT, /group, {}
			DELETE, /group, [1]
			GET, /group/export, ''
			GET, /template/page, ''
			GET, /template/list, ''
			GET, /template/1, ''
			POST, /template, {}
			PUT, /template, {}
			DELETE, /template, [1]
			GET, /template/export, ''
			GET, /template/online, ''
			GET, /template/checkVersion, ''
			GET, /templateGroup/page, ''
			GET, /templateGroup/1, ''
			POST, /templateGroup, {}
			PUT, /templateGroup, {}
			DELETE, /templateGroup, [1]
			GET, /templateGroup/export, ''
			""")
	void rejectsUsersWithoutCodegenPermissions(String method, String path, String body) throws Exception {
		login("GENERAL_USER");
		mvc.perform(request(HttpMethod.valueOf(method), path).contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isForbidden());
	}

	@Test
	void datasourceViewOnlyAllowsDatasourceReads() throws Exception {
		login("codegen_dsconf_view");
		mvc.perform(get("/dsconf/list")).andExpect(status().isOk());
		mvc.perform(post("/dsconf").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden());
		mvc.perform(get("/dsconf/doc?dsName=master")).andExpect(status().isForbidden());
		mvc.perform(get("/table/list/master")).andExpect(status().isForbidden());
	}

	@Test
	void tableViewOnlyAllowsTableReads() throws Exception {
		login("codegen_table_view");
		mvc.perform(get("/table/list/master")).andExpect(status().isOk());
		mvc.perform(get("/table/ddl/master/demo")).andExpect(status().isOk());
		mvc.perform(get("/dsconf/list")).andExpect(status().isForbidden());
		mvc.perform(get("/table/master/demo")).andExpect(status().isForbidden());
		mvc.perform(get("/table/sync/master/demo")).andExpect(status().isForbidden());
		mvc.perform(get("/table/export?dsName=master")).andExpect(status().isForbidden());
	}

	@ParameterizedTest
	@CsvSource(textBlock = """
			GET, /template/online, '', codegen_template_view, codegen_template_add
			PUT, /create-table, {}, codegen_table_add, codegen_createtable_edit
			DELETE, /create-table/1, '', codegen_table_add, codegen_createtable_del
			DELETE, /create-table, [1], codegen_table_add, codegen_createtable_del
			GET, /create-table/list, '', codegen_table_view, codegen_createtable_view
			GET, /generator/preview?tableId=1, '', codegen_table_view, codegen_generator_preview
			GET, /generator/download?tableIds=1, '', codegen_generator_preview, codegen_generator_download
			GET, /generator/code?tableIds=1, '', codegen_generator_download, codegen_generator_write
			GET, /generator/check-path?path=demo, '', codegen_generator_preview, codegen_generator_write
			GET, /group/list, '', codegen_template_view, codegen_group_view
			GET, /templateGroup/1, '', codegen_group_view, codegen_templateGroup_view
			POST, /fieldtype, {}, codegen_fieldtype_view, codegen_fieldtype_add
			PUT, /fieldtype, {}, codegen_fieldtype_view, codegen_fieldtype_edit
			DELETE, /fieldtype, [1], codegen_fieldtype_view, codegen_fieldtype_del
			GET, /fieldtype/export, '', codegen_fieldtype_view, codegen_fieldtype_export
			""")
	void requiresMatchingPermission(String method, String path, String body, String insufficient, String required)
			throws Exception {
		var action = request(HttpMethod.valueOf(method), path).contentType(MediaType.APPLICATION_JSON).content(body);
		login(insufficient);
		mvc.perform(action).andExpect(status().isForbidden());
		login(required);
		mvc.perform(action).andExpect(status().isOk());
	}

	private void login(String... permissions) {
		SecurityContextHolder.getContext()
			.setAuthentication(UsernamePasswordAuthenticationToken.authenticated("user", null,
					AuthorityUtils.createAuthorityList(permissions)));
	}

}

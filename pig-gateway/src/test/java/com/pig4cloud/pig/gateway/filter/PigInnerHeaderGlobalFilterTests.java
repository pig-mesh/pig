package com.pig4cloud.pig.gateway.filter;

import com.pig4cloud.pig.common.core.constant.SecurityConstants;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PigInnerHeaderGlobalFilterTests {

	@Test
	void stripsForgedInnerHeaderAddedAfterRequestFilter() {
		// 模拟 Actuator 注入路由中 order 大于 PigRequestGlobalFilter(10) 的
		// AddRequestHeader(from=Y) 已把内部标记重新写入请求头
		MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/evil/token/page")
			.header(SecurityConstants.FROM, SecurityConstants.FROM_IN)
			.build());
		AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
		GatewayFilterChain chain = next -> {
			forwarded.set(next);
			return Mono.empty();
		};

		new PigInnerHeaderGlobalFilter().filter(exchange, chain).block();

		assertThat(forwarded.get().getRequest().getHeaders().getFirst(SecurityConstants.FROM)).isNull();
	}

	@Test
	void runsAfterRouteFiltersButBeforeRouting() {
		int order = new PigInnerHeaderGlobalFilter().getOrder();
		// 路由过滤器 order 为其在路由定义中的序号，注入再多 dummy 过滤器也远小于此值
		assertThat(order).isGreaterThan(1000);
		assertThat(order).isLessThan(Ordered.LOWEST_PRECEDENCE - 1);
	}

}

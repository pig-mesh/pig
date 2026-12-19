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

package com.pig4cloud.pig.gateway.filter;

import com.pig4cloud.pig.common.core.constant.SecurityConstants;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 在转发到下游服务前再次清洗内部调用标记头 {@code from}。
 * <p>
 * {@link PigRequestGlobalFilter} 在 order 10 清洗该请求头，但路由过滤器
 * （如通过 Actuator 注入的 AddRequestHeader）的 order 按其在路由定义中的
 * 位置依次递增，排在第 11 位及之后的过滤器可以在清洗之后重新写入
 * {@code from: Y}，从而伪造内部调用绕过 {@code @Inner} 校验。
 * 本过滤器在路由过滤器全部执行完、请求转发到下游之前再清洗一次，
 * 保证经网关转发的请求永远不携带内部调用标记；服务间内部调用走 Feign
 * 直连，不经过网关，不受影响。
 *
 * @author lengleng
 */
@Component
public class PigInnerHeaderGlobalFilter implements GlobalFilter, Ordered {

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		ServerHttpRequest request = exchange.getRequest()
			.mutate()
			.headers(httpHeaders -> httpHeaders.remove(SecurityConstants.FROM))
			.build();
		return chain.filter(exchange.mutate().request(request).build());
	}

	@Override
	public int getOrder() {
		// 路由过滤器的 order 为其在路由定义中的序号（从 1 递增），
		// 取接近最低优先级保证在本过滤器执行时它们都已运行，
		// 同时仍早于 Netty/Forward/WebSocket 路由过滤器（LOWEST_PRECEDENCE 附近）。
		return Ordered.LOWEST_PRECEDENCE - 2;
	}

}

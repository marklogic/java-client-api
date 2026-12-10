/*
 * Copyright (c) 2010-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.client.impl.okhttp;

import com.marklogic.client.DatabaseClientFactory;
import com.marklogic.client.extra.okhttpclient.OkHttpClientConfigurator;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * MarkLogic closes an idle connection after 5 seconds, so the pool shared by every client must drop an idle connection
 * before then. MockWebServer never closes an idle connection, so a connection is only replaced here when the pool has
 * dropped it. StreamingRequestOnReusedConnectionTest covers the same scenario against MarkLogic.
 */
class OkHttpUtilConnectionPoolTest {

	@Test
	void connectionIsReusedRightAway() throws Exception {
		try (MockWebServer server = newServerWithTwoResponses()) {
			OkHttpClient client = OkHttpUtil.newClientBuilder().build();
			try {
				sendRequest(client, server);
				sendRequest(client, server);

				assertEquals(server.takeRequest().getConnectionIndex(), server.takeRequest().getConnectionIndex(),
					"The pool must still reuse a connection that has only just become idle");
			} finally {
				client.connectionPool().evictAll();
			}
		}
	}

	@Test
	void idleConnectionIsDroppedBeforeMarkLogicWouldCloseIt() throws Exception {
		try (MockWebServer server = newServerWithTwoResponses()) {
			OkHttpClient client = OkHttpUtil.newClientBuilder().build();
			try {
				sendRequest(client, server);
				final long idleSince = System.nanoTime();
				while (client.connectionPool().idleConnectionCount() > 0 && secondsSince(idleSince) < 5) {
					Thread.sleep(100);
				}
				assertEquals(0, client.connectionPool().idleConnectionCount(),
					"The connection must be dropped before it has been idle for 5 seconds, which is when MarkLogic closes it");
				sendRequest(client, server);

				assertNotEquals(server.takeRequest().getConnectionIndex(), server.takeRequest().getConnectionIndex());
			} finally {
				client.connectionPool().evictAll();
			}
		}
	}

	@Test
	void configuratorCanReplaceThePool() {
		final ConnectionPool customPool = new ConnectionPool(5, 1, TimeUnit.MINUTES);
		OkHttpClientConfigurator configurator = builder -> builder.connectionPool(customPool);

		OkHttpClient client = OkHttpUtil.newOkHttpClientBuilder("localhost",
			new DatabaseClientFactory.BasicAuthContext("user", "password"), List.of(configurator)).build();

		assertSame(customPool, client.connectionPool(),
			"An application behind a load balancer must be able to keep connections for longer than the default");
	}

	private static MockWebServer newServerWithTwoResponses() throws Exception {
		MockWebServer server = new MockWebServer();
		server.enqueue(new MockResponse.Builder().code(200).body("{}").build());
		server.enqueue(new MockResponse.Builder().code(200).body("{}").build());
		server.start();
		return server;
	}

	private static void sendRequest(OkHttpClient client, MockWebServer server) throws Exception {
		try (Response response = client.newCall(new Request.Builder().url(server.url("/v1/ping")).build()).execute()) {
			assertEquals(200, response.code());
			response.body().string();
		}
	}

	private static long secondsSince(long nanoTime) {
		return TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - nanoTime);
	}
}

/*
 * Copyright (c) 2010-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.client.test;

import com.marklogic.client.DatabaseClient;
import com.marklogic.client.DatabaseClientBuilder;
import com.marklogic.client.DatabaseClientFactory;
import com.marklogic.client.io.Format;
import com.marklogic.client.io.InputStreamHandle;
import com.marklogic.client.io.StringHandle;
import com.marklogic.client.row.RowManager;
import com.marklogic.client.test.junit5.RequiresML11;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs against a real MarkLogic, as a one-shot request body (e.g. an InputStream) can only be sent once, so a
 * connection that MarkLogic has closed must never be picked for it. If it were, the body would be consumed by the
 * failed attempt and OkHttp's silent retry would store an empty document.
 */
@ExtendWith(RequiresML11.class)
class StreamingRequestOnReusedConnectionTest {

	private static final String URI = "/test/streaming-on-reused-connection.json";
	private static final String CONTENT = "{\"hello\":\"streamed content that must arrive in full\"}";

	private DatabaseClient client;

	@AfterEach
	void afterEach() {
		// withGzippedResponsesDisabled adds a global configurator that must not affect other tests
		DatabaseClientFactory.removeConfigurators();
		Common.newClient().newJSONDocumentManager().delete(URI);
		if (client != null) {
			client.release();
		}
	}

	@Test
	void streamingWriteRightAfterGzippedRowsRequest() {
		client = newClientBuilderWithoutRetryInterceptor().build();
		queryRows();
		writeStreamedDocument();
		verifyDocumentWasWrittenInFull();
	}

	@Test
	void streamingWriteAfterConnectionWasIdleLongerThanMarkLogicKeepAlive() throws InterruptedException {
		// With gzip on, MarkLogic closes the connection after nearly every response, so gzip must be off to have a
		// connection that stays in the pool
		client = newClientBuilderWithoutRetryInterceptor().withGzippedResponsesDisabled().build();
		queryRows();
		// MarkLogic closes an idle connection after 5 seconds, and OkHttp does not check a connection that was idle for
		// less than 10 seconds before it sends a request with a body on it
		Thread.sleep(7000);
		writeStreamedDocument();
		verifyDocumentWasWrittenInFull();
	}

	/**
	 * Loading {@code Common} adds an interceptor that sends a request again after an IOException. An application's
	 * client does not have it, so it is removed for a failed write to fail the test rather than be retried.
	 */
	private static DatabaseClientBuilder newClientBuilderWithoutRetryInterceptor() {
		DatabaseClientBuilder builder = Common.newClientBuilder();
		DatabaseClientFactory.removeConfigurators();
		return builder;
	}

	private void queryRows() {
		RowManager rowManager = client.newRowManager();
		rowManager.resultRows(rowManager.newPlanBuilder().fromDocUris("/optic/test/musician1.json")).forEach(row -> {
		});
	}

	private void writeStreamedDocument() {
		client.newJSONDocumentManager().write(URI,
			new InputStreamHandle(new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8)))
				.withFormat(Format.JSON));
	}

	private void verifyDocumentWasWrittenInFull() {
		String stored = Common.newClient().newJSONDocumentManager().read(URI, new StringHandle()).get();
		assertEquals(CONTENT, stored);
	}
}

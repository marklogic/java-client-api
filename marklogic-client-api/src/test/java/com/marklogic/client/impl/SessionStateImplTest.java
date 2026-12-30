/*
 * Copyright (c) 2010-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.client.impl;

import org.junit.jupiter.api.Test;

import java.util.PrimitiveIterator;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionStateImplTest {

	@Test
	void sessionIdsAreAlwaysSixteenHexDigits() {
		// Without zero-padding, 1 in 16 IDs would be shorter than 16 digits.
		for (int i = 0; i < 1000; i++) {
			String sessionId = new SessionStateImpl().getSessionId();
			assertTrue(sessionId.matches("[0-9a-f]{16}"), "Unexpected session ID: " + sessionId);
		}
	}

	@Test
	void leadingZerosArePreserved() {
		assertEquals("0123456789abcdef", SessionStateImpl.generateSessionId(() -> 0x0123456789abcdefL));
		assertEquals("0000000000000001", SessionStateImpl.generateSessionId(() -> 1L));
		assertEquals("ffffffffffffffff", SessionStateImpl.generateSessionId(() -> -1L));
	}

	@Test
	void zeroIsNeverUsed() {
		PrimitiveIterator.OfLong values = LongStream.of(0, 0, 42).iterator();
		assertEquals("000000000000002a", SessionStateImpl.generateSessionId(values::nextLong));
	}
}

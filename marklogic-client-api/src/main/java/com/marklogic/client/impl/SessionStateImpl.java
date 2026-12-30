/*
 * Copyright (c) 2010-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.client.impl;

import com.marklogic.client.ClientCookie;
import com.marklogic.client.SessionState;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

public class SessionStateImpl implements SessionState {

	// The server uses the session ID as the key of its session, so the ID must not be predictable. A
	// non-cryptographic generator such as ThreadLocalRandom reveals its future output once a single ID is seen.
	private static final SecureRandom RANDOM = new SecureRandom();

	private List<ClientCookie> cookies;
	private String sessionId;
	private AtomicBoolean setCreatedTimestamp;
	private Calendar created;

	public SessionStateImpl() {
		sessionId = generateSessionId(RANDOM::nextLong);
		cookies = new ArrayList<>();
		setCreatedTimestamp = new AtomicBoolean(false);
	}

	/**
	 * Returns the ID as exactly 16 hexadecimal digits, because some MarkLogic versions ignore a shorter session ID.
	 * Zero is never returned, as MarkLogic does not accept a zero session ID.
	 */
	static String generateSessionId(LongSupplier randomLongs) {
		long id;
		do {
			id = randomLongs.getAsLong();
		} while (id == 0);
		return String.format("%016x", id);
	}

	@Override
	public String getSessionId() {
		return sessionId;
	}

	List<ClientCookie> getCookies() {
		return cookies;
	}

	void setCookies(List<ClientCookie> cookies) {
		if (cookies != null) {
			if (setCreatedTimestamp.compareAndSet(false, true)) {
				for (ClientCookie cookie : cookies) {
					// Drop the SessionId cookie received from the server. We add it every
					// time we make a request with a SessionState object passed
					if (cookie.getName().equalsIgnoreCase("SessionId")) continue;
					this.cookies.add(cookie);
				}
				created = Calendar.getInstance();
			}
		}
	}

	Calendar getCreatedTimestamp() {
		return created;
	}
}

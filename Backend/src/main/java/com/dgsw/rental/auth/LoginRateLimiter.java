package com.dgsw.rental.auth;

import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Reserve both budgets before password verification; never evict a live account budget. */
@Component
public class LoginRateLimiter {

	private static final Duration WINDOW = Duration.ofMinutes(1);
	private final Clock clock;
	private final int accountLimit;
	private final int sourceLimit;
	private final int capacity;
	private final Map<String, Budget> budgets = new HashMap<>();

	@Autowired
	public LoginRateLimiter(@Value("${app.security.login.account-limit:10}") int accountLimit,
		@Value("${app.security.login.source-limit:600}") int sourceLimit) {
		this(Clock.systemUTC(), accountLimit, sourceLimit, 10_000);
	}

	LoginRateLimiter(Clock clock, int accountLimit, int sourceLimit, int capacity) {
		if (accountLimit < 1 || sourceLimit < 1 || capacity < 2) throw new IllegalArgumentException("Login limits must be positive");
		this.clock = clock;
		this.accountLimit = accountLimit;
		this.sourceLimit = sourceLimit;
		this.capacity = capacity;
	}

	public synchronized void check(String loginId, String remoteAddress) {
		Instant now = clock.instant();
		budgets.values().removeIf(b -> !b.until().isAfter(now));
		String normalized = loginId.trim();
		// A valid stored login ID is at most 30 characters; invalid oversized IDs share one bounded key.
		String account = "account:" + (normalized.length() <= 30 ? normalized : "<invalid>");
		String source = "source:" + remoteAddress;
		Budget a = budgets.getOrDefault(account, new Budget(now.plus(WINDOW), 0));
		Budget s = budgets.getOrDefault(source, new Budget(now.plus(WINDOW), 0));
		int newKeys = (budgets.containsKey(account) ? 0 : 1) + (budgets.containsKey(source) ? 0 : 1);
		if (a.used() >= accountLimit || s.used() >= sourceLimit || budgets.size() + newKeys > capacity) {
			throw new ApiException(ErrorCode.LOGIN_RATE_LIMITED);
		}
		budgets.put(account, new Budget(a.until(), a.used() + 1));
		budgets.put(source, new Budget(s.until(), s.used() + 1));
	}

	private record Budget(Instant until, int used) {
	}
}

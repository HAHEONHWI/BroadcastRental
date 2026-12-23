package com.dgsw.rental.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dgsw.rental.common.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class LoginRateLimiterTests {

	@Test
	void countersExpireWithoutCookiesOrSuccessfulLoginResets() {
		Clock clock = mock(Clock.class);
		Instant now = Instant.parse("2026-10-29T00:00:00Z");
		when(clock.instant()).thenReturn(now);
		LoginRateLimiter limiter = new LoginRateLimiter(clock, 1, 2, 100);
		limiter.check(" user ", "source-a");
		assertThatThrownBy(() -> limiter.check("user", "source-b")).isInstanceOf(ApiException.class);
		limiter.check("another", "source-a");
		assertThatThrownBy(() -> limiter.check("third", "source-a")).isInstanceOf(ApiException.class);
		when(clock.instant()).thenReturn(now.plusSeconds(60));
		limiter.check("user", "source-a");
	}

	@Test
	void capacityDoesNotEvictLiveAccountBudgets() {
		LoginRateLimiter limiter = new LoginRateLimiter(Clock.systemUTC(), 2, 100, 3);
		limiter.check("a", "source");
		limiter.check("b", "source");
		assertThatThrownBy(() -> limiter.check("c", "source")).isInstanceOf(ApiException.class);
		limiter.check("a", "source");
		assertThatThrownBy(() -> limiter.check("a", "other-source")).isInstanceOf(ApiException.class);
	}

	@Test
	void concurrentRequestsCannotOverspendAccountBudget() throws Exception {
		LoginRateLimiter limiter = new LoginRateLimiter(Clock.systemUTC(), 3, 100, 100);
		CountDownLatch start = new CountDownLatch(1);
		try (var pool = Executors.newFixedThreadPool(8)) {
			List<Future<Boolean>> results = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				results.add(pool.submit(() -> {
					start.await();
					try {
						limiter.check("user", "source");
						return true;
					} catch (ApiException limited) {
						assertThat(limited.getCode().name()).isEqualTo("LOGIN_RATE_LIMITED");
						return false;
					}
				}));
			}
			start.countDown();
			int allowed = 0;
			for (Future<Boolean> result : results) if (result.get()) allowed++;
			assertThat(allowed).isEqualTo(3);
		}
	}
}

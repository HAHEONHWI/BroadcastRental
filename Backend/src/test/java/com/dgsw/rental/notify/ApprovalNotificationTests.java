package com.dgsw.rental.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.event.TransactionalEventListenerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

class ApprovalNotificationTests {

	private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
	private final JavaMailSender sender = mock(JavaMailSender.class);
	private AnnotationConfigApplicationContext context;

	@BeforeEach
	void setUp() {
		ObjectProvider<JavaMailSender> provider = new StaticListableBeanFactory(
			Map.of("mailSender", sender)).getBeanProvider(JavaMailSender.class);
		when(jdbc.queryForList(anyString(), anyMap(), eq(String.class))).thenAnswer(call -> {
			String sql = call.getArgument(0);
			return sql.contains("FROM app_setting") ? List.of("true") : List.of("borrower@example.test");
		});
		context = new AnnotationConfigApplicationContext();
		context.registerBean(TransactionalEventListenerFactory.class);
		context.registerBean(NotificationService.class, () -> new NotificationService(jdbc, provider, "", "sender@example.test"));
		context.refresh();
		TransactionSynchronizationManager.initSynchronization();
		TransactionSynchronizationManager.setActualTransactionActive(true);
	}

	@AfterEach
	void tearDown() {
		TransactionSynchronizationManager.clearSynchronization();
		TransactionSynchronizationManager.setActualTransactionActive(false);
		context.close();
	}

	@Test
	void approvalIsDeliveredToTheBorrowerOnlyAfterCommit() {
		// Given an approval in a transaction that has not committed.
		context.publishEvent(new NotificationService.ReservationApproved(7, "[대여 승인] R-TEST"));
		verify(sender, never()).send(any(SimpleMailMessage.class));

		// When the transaction commits.
		TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);

		// Then only the borrower's address receives the approval.
		ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(sender).send(mail.capture());
		assertThat(mail.getValue().getBcc()).containsExactly("borrower@example.test");
		verify(jdbc).queryForList(anyString(), eq(Map.of("id", 7L)), eq(String.class));
	}

	@Test
	void rolledBackApprovalDoesNotSendMail() {
		context.publishEvent(new NotificationService.ReservationApproved(7, "[대여 승인] R-ROLLBACK"));

		TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

		verify(sender, never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void disabledApprovalNotificationsDoNotSendMail() {
		when(jdbc.queryForList(anyString(), eq(Map.of("key", "notify.reservation-approved")), eq(String.class)))
			.thenReturn(List.of("false"));
		context.publishEvent(new NotificationService.ReservationApproved(7, "[대여 승인] R-DISABLED"));

		TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);

		verify(sender, never()).send(any(SimpleMailMessage.class));
	}
}

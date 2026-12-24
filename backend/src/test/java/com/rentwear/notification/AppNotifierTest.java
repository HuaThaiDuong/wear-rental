package com.rentwear.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/** Phần nghe khai báo đúng như D14 sẽ viết (contract Iter4 10.4). */
@SpringJUnitConfig
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AppNotifierTest {
    @Autowired
    private AppNotifier notifier;

    @Autowired
    private Listener listener;

    @Autowired
    private TransactionTemplate tx;

    @Test
    void insideTransaction_deliveredOnlyAfterCommit() {
        tx.executeWithoutResult(s -> {
            notifier.publish(NotificationKind.ORDER_CONFIRMED, 7L);
            assertThat(listener.received).isEmpty();
        });
        assertThat(listener.received).containsExactly(new NotificationEvent(NotificationKind.ORDER_CONFIRMED, 7L));
    }

    @Test
    void transactionRolledBack_nothingDelivered() {
        tx.executeWithoutResult(s -> {
            notifier.publish(NotificationKind.ORDER_CONFIRMED, 7L);
            s.setRollbackOnly();
        });
        assertThat(listener.received).isEmpty();
    }

    @Test
    void outsideTransaction_deliveredRightAway() {
        notifier.publish(NotificationKind.FITTING_BOOKED, 3L);
        assertThat(listener.received).containsExactly(new NotificationEvent(NotificationKind.FITTING_BOOKED, 3L));
    }

    @Test
    void neverThrows() {
        ApplicationEventPublisher broken = mock();
        willThrow(new IllegalStateException("hỏng")).given(broken).publishEvent(any(Object.class));
        assertThatCode(() -> new AppNotifier(broken).publish(NotificationKind.ORDER_CANCELLED, 1L))
                .doesNotThrowAnyException();
    }

    static class Listener {
        private final List<NotificationEvent> received = new ArrayList<>();

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
        void on(NotificationEvent e) {
            received.add(e);
        }
    }

    @Configuration
    @EnableTransactionManagement
    @Import(AppNotifier.class)
    static class Config {
        @Bean
        Listener listener() {
            return new Listener();
        }

        // Không cần DB: chỉ cần Spring mở/đóng transaction thật
        @Bean
        TransactionTemplate tx() {
            return new TransactionTemplate(new AbstractPlatformTransactionManager() {
                @Override
                protected Object doGetTransaction() {
                    return new Object();
                }

                @Override
                protected void doBegin(Object transaction, TransactionDefinition definition) {
                }

                @Override
                protected void doCommit(DefaultTransactionStatus status) {
                }

                @Override
                protected void doRollback(DefaultTransactionStatus status) {
                }
            });
        }
    }
}

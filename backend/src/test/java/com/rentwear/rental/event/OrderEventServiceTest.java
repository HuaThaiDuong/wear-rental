package com.rentwear.rental.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.config.TimeConfig;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

class OrderEventServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-22T03:00:00Z");

    private final OrderEventRepository repository = mock();
    private final UserRepository userRepository = mock();
    private final OrderEventService service =
            new OrderEventService(repository, userRepository, Clock.fixed(NOW, TimeConfig.VIETNAM));

    private OrderEvent saved() {
        ArgumentCaptor<OrderEvent> event = ArgumentCaptor.captor();
        verify(repository).save(event.capture());
        return event.getValue();
    }

    @Test
    void log_staffAction_keepsActor() {
        User staff = new User();
        given(userRepository.getReferenceById(2L)).willReturn(staff);

        service.log(123L, OrderEventType.PAYMENT_CONFIRMED, "Thu 4.800.000đ tiền mặt", 2L);

        OrderEvent e = saved();
        assertThat(e.getOrderId()).isEqualTo(123L);
        assertThat(e.getType()).isEqualTo(OrderEventType.PAYMENT_CONFIRMED);
        assertThat(e.getMessage()).isEqualTo("Thu 4.800.000đ tiền mặt");
        assertThat(e.getActor()).isSameAs(staff);
        assertThat(e.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void log_systemOrCustomer_noActor() {
        service.log(123L, OrderEventType.EXPIRED, "Hết giờ", null);

        assertThat(saved().getActor()).isNull();
        verifyNoInteractions(userRepository);
    }

    @Test
    void log_mustRunInsideCallersTransaction() throws Exception {
        Transactional tx = AnnotatedElementUtils.findMergedAnnotation(OrderEventService.class.getMethod("log",
                Long.class, OrderEventType.class, String.class, Long.class), Transactional.class);
        assertThat(tx.propagation()).isEqualTo(Propagation.MANDATORY);
    }

    @Test
    void log_messageOver500_cut_notInsideEmoji() {
        service.log(123L, OrderEventType.PICKED_UP, "a".repeat(600), null);
        assertThat(saved().getMessage()).hasSize(500);
    }

    @Test
    void log_emojiAtLimit_droppedWhole() {
        service.log(123L, OrderEventType.PICKED_UP, "a".repeat(499) + "😀", null);
        assertThat(saved().getMessage()).isEqualTo("a".repeat(499));
    }

    @Test
    void vnd_dotsBetweenThousands() {
        assertThat(OrderEventService.vnd(4_800_000)).isEqualTo("4.800.000đ");
        assertThat(OrderEventService.vnd(0)).isEqualTo("0đ");
    }
}

package com.clothingstore.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExpiredOrdersTest {

    @Test
    void oneBrokenOrderDoesNotHoldUpTheOthers() {
        OrderRepository orders = mock();
        OrderService service = mock();
        var broken = UUID.randomUUID();
        var fine = UUID.randomUUID();
        var alreadyPaid = UUID.randomUUID();
        when(orders.findExpired(any(), anyInt())).thenReturn(List.of(broken, fine, alreadyPaid));
        when(service.expire(broken)).thenThrow(new IllegalStateException("broken"));
        when(service.expire(fine)).thenReturn(true);

        assertThat(new ExpiredOrders(orders, service, Clock.systemUTC()).release())
                .isEqualTo(1);
    }

    @Test
    void addressesDoNotEndUpInLogs() {
        var address = new Address("Asha Rao", "9876543210", "12 MG Road", "", "Bengaluru", "Karnataka", "560001");
        assertThat(address.toString()).contains("560001").doesNotContain("Asha", "9876543210", "MG Road");
    }
}

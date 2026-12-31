package com.clothingstore.orders;

import java.util.UUID;

/** What other modules may do with orders. */
public interface Orders {

    /** Finds the customer's own order, or reports that it does not exist. */
    PayableOrder findPayable(UUID accountId, String number);

    /**
     * Marks an order as paid. If it expired before the money arrived, this reserves the items again.
     *
     * @return false if the customer cannot get this order any more, so the money must go back
     */
    boolean confirmPaid(UUID orderId);
}

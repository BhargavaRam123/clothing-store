package com.clothingstore.catalogue;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** What the rest of the shop may do with the catalogue. */
public interface Stock {

    /** Only products that are in the shop right now; anything else is left out. */
    List<StockItem> find(Collection<UUID> variantIds);

    /** Takes items out of stock and returns false, changing nothing, if there are not enough. */
    boolean take(UUID variantId, int quantity);

    /** Returns items that were taken but not sold. Works for archived products too. */
    void putBack(UUID variantId, int quantity);
}

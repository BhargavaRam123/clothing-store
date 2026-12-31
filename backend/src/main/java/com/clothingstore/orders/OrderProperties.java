package com.clothingstore.orders;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param open whether customers can place orders
 * @param hold how long stock is kept for an order that is not paid
 * @param notice shown at checkout, for example that payments are only a test
 */
@Validated
@ConfigurationProperties("store.orders")
record OrderProperties(
        boolean open,
        @NotNull Duration hold,
        @DefaultValue("") String notice) {}

package com.clothingstore.payments;

import com.clothingstore.auth.SignedIn;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders/{number}/payment")
class PaymentController {

    record Confirmation(
            @NotNull @Pattern(regexp = "pay_\\w{1,36}") String paymentId,
            @NotBlank @Size(max = 200) String signature) {}

    record StateView(PaymentService.State state) {}

    private final PaymentService service;

    PaymentController(PaymentService service) {
        this.service = service;
    }

    @GetMapping
    StateView state(@AuthenticationPrincipal SignedIn customer, @PathVariable @Size(max = 12) String number) {
        return new StateView(service.state(customer.getId(), number));
    }

    @PostMapping
    PaymentService.Checkout start(
            @AuthenticationPrincipal SignedIn customer, @PathVariable @Size(max = 12) String number) {
        return service.start(customer.getId(), number);
    }

    @PostMapping("/confirm")
    StateView confirm(
            @AuthenticationPrincipal SignedIn customer,
            @PathVariable @Size(max = 12) String number,
            @Valid @RequestBody Confirmation confirmation) {
        service.confirm(customer.getId(), number, confirmation.paymentId(), confirmation.signature());
        return state(customer, number);
    }
}

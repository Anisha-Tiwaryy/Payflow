package com.anisha.payflow.payment.api;

import com.anisha.payflow.payment.api.PaymentDtos.AmountRequest;
import com.anisha.payflow.payment.api.PaymentDtos.CreatePaymentRequest;
import com.anisha.payflow.payment.api.PaymentDtos.PaymentResponse;
import com.anisha.payflow.payment.service.PaymentService;
import com.anisha.payflow.payment.service.PaymentService.AuthorizeCommand;
import com.anisha.payflow.payment.service.PaymentService.AuthorizeResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {
        AuthorizeResult result = service.authorize(idempotencyKey,
                new AuthorizeCommand(request.customerId(), request.merchantId(), request.amount(), request.currency()));
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(PaymentResponse.from(result.payment()));
    }

    @GetMapping("/{id}")
    public PaymentResponse get(@PathVariable UUID id) {
        return PaymentResponse.from(service.get(id));
    }

    @PostMapping("/{id}/capture")
    public PaymentResponse capture(@PathVariable UUID id, @Valid @RequestBody(required = false) AmountRequest body) {
        return PaymentResponse.from(service.capture(id, amountOf(body)));
    }

    @PostMapping("/{id}/refund")
    public PaymentResponse refund(@PathVariable UUID id, @Valid @RequestBody(required = false) AmountRequest body) {
        return PaymentResponse.from(service.refund(id, amountOf(body)));
    }

    @PostMapping("/{id}/void")
    public PaymentResponse voidAuthorization(@PathVariable UUID id) {
        return PaymentResponse.from(service.voidAuthorization(id));
    }

    private static BigDecimal amountOf(AmountRequest body) {
        return body == null ? null : body.amount();
    }
}

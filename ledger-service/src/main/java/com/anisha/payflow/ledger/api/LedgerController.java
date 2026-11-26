package com.anisha.payflow.ledger.api;

import com.anisha.payflow.ledger.domain.LedgerEntry;
import com.anisha.payflow.ledger.domain.TransactionType;
import com.anisha.payflow.ledger.service.LedgerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerController {

    public record PostTransactionRequest(
            @NotNull UUID paymentId,
            @NotNull TransactionType type,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
            @NotBlank @Size(max = 150) String reference) { }

    public record EntryResponse(UUID id, UUID transactionId, UUID paymentId, String type, String account,
                                String direction, BigDecimal amount, String currency, Instant createdAt) {
        static EntryResponse from(LedgerEntry e) {
            return new EntryResponse(e.getId(), e.getTransactionId(), e.getPaymentId(), e.getType().name(),
                    e.getAccount(), e.getDirection().name(), e.getAmount(), e.getCurrency(), e.getCreatedAt());
        }
    }

    public record TransactionResponse(UUID transactionId, boolean replayed, List<EntryResponse> entries) { }

    private final LedgerService service;

    public LedgerController(LedgerService service) {
        this.service = service;
    }

    @PostMapping("/transactions")
    public ResponseEntity<TransactionResponse> post(@Valid @RequestBody PostTransactionRequest req) {
        LedgerService.PostResult result = service.post(req.paymentId(), req.type(), req.amount(),
                req.currency(), req.reference());
        TransactionResponse body = new TransactionResponse(result.transactionId(), result.replayed(),
                result.entries().stream().map(EntryResponse::from).toList());
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(body);
    }

    @GetMapping("/payments/{paymentId}/entries")
    public List<EntryResponse> entries(@PathVariable UUID paymentId) {
        return service.entriesForPayment(paymentId).stream().map(EntryResponse::from).toList();
    }

    @GetMapping("/accounts/{account}/balance")
    public LedgerService.Balance balance(@PathVariable String account,
                                         @RequestParam(defaultValue = "INR") String currency) {
        return service.balance(account, currency);
    }
}

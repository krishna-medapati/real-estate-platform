package com.primehaven.payment.controller;

import com.primehaven.payment.dto.PaymentRequest;
import com.primehaven.payment.entity.Payment;
import com.primehaven.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** CORS is handled once, at the API Gateway, so there is deliberately no @CrossOrigin here. */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<Payment> pay(@Valid @RequestBody PaymentRequest request,
                                       Authentication auth,
                                       @RequestHeader("Authorization") String bearerToken) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.pay(request, auth.getName(), bearerToken));
    }

    @GetMapping
    public ResponseEntity<List<Payment>> getAll(Authentication auth) {
        if (isAgent(auth)) {
            return ResponseEntity.ok(paymentService.findAll());
        }
        return ResponseEntity.ok(paymentService.findByUser(auth.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Payment> getById(@PathVariable Long id, Authentication auth) {
        Payment payment = paymentService.findById(id);
        if (!isAgent(auth) && !payment.getUserId().equals(auth.getName())) {
            throw new AccessDeniedException("Not your payment");
        }
        return ResponseEntity.ok(payment);
    }

    @PatchMapping("/{id}/refund")
    public ResponseEntity<Payment> refund(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.refund(id));
    }

    private boolean isAgent(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_AGENT"));
    }
}

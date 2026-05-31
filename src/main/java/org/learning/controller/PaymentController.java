package org.learning.controller;

import org.learning.model.PaymentRequest;
import org.learning.model.PaymentResult;
import org.learning.model.PaymentStatus;
import org.learning.model.RefundResult;
import org.learning.service.MockPaymentService;
import org.learning.service.PaymentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/payment")
public class PaymentController {

    private final PaymentService paymentService = new MockPaymentService();

    @PostMapping("/initiate")
    public PaymentResult initiatePayment(@RequestBody PaymentRequest paymentRequest) {
        return paymentService.initiatePayment(paymentRequest);
    }

    @GetMapping("/status")
    public PaymentStatus checkPaymentStatus(@RequestParam String transactionId) {
        return paymentService.checkStatus(transactionId);
    }

    @PostMapping("/refund")
    public RefundResult initiateRefund(@RequestParam String transactionId, @RequestParam BigDecimal amount) {
        return paymentService.initiateRefund(transactionId, amount);
    }
}

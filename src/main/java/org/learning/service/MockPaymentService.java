package org.learning.service;

import org.learning.model.PaymentRequest;
import org.learning.model.PaymentResult;
import org.learning.model.PaymentStatus;
import org.learning.model.RefundResult;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MockPaymentService implements PaymentService {

    private final Map<String, PaymentResult.Status> transactionStore = new ConcurrentHashMap<>();
    private static final double FAILURE_RATE = 0.1;

    @Override
    public PaymentResult initiatePayment(PaymentRequest paymentRequest) {
        String transactionId = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        boolean success = Math.random() > FAILURE_RATE;

        if (success) {
            transactionStore.put(transactionId, PaymentResult.Status.SUCCESS);
            return new PaymentResult(transactionId, "MOCK_GATEWAY", PaymentResult.Status.SUCCESS,
                    "Payment of " + paymentRequest.getAmount() + " processed successfully");
        } else {
            transactionStore.put(transactionId, PaymentResult.Status.FAILED);
            return new PaymentResult(transactionId, "MOCK_GATEWAY", PaymentResult.Status.FAILED,
                    "Payment declined by gateway");
        }
    }

    @Override
    public PaymentStatus checkStatus(String transactionId) {
        PaymentResult.Status status = transactionStore.get(transactionId);
        if (status == null) {
            return new PaymentStatus(transactionId, null, "Transaction not found");
        }
        return new PaymentStatus(transactionId, status, "Status: " + status.name());
    }

    @Override
    public RefundResult initiateRefund(String transactionId, BigDecimal amount) {
        PaymentResult.Status originalStatus = transactionStore.get(transactionId);
        if (originalStatus == null) {
            return new RefundResult(null, transactionId, amount,
                    RefundResult.Status.FAILED, "Original transaction not found");
        }
        if (originalStatus != PaymentResult.Status.SUCCESS) {
            return new RefundResult(null, transactionId, amount,
                    RefundResult.Status.FAILED, "Can only refund successful transactions");
        }

        String refundTxnId = "RFD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        transactionStore.put(transactionId, PaymentResult.Status.PENDING);

        return new RefundResult(refundTxnId, transactionId, amount,
                RefundResult.Status.SUCCESS, "Refund of " + amount + " initiated successfully");
    }
}

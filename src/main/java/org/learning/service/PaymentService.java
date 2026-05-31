package org.learning.service;

import org.learning.model.PaymentRequest;
import org.learning.model.PaymentResult;
import org.learning.model.PaymentStatus;
import org.learning.model.RefundResult;

import java.math.BigDecimal;

public interface PaymentService {

    PaymentResult initiatePayment(PaymentRequest paymentRequest);

    PaymentStatus checkStatus(String transactionId);

    RefundResult initiateRefund(String transactionId, BigDecimal amount);
}

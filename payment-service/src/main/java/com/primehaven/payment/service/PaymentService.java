package com.primehaven.payment.service;

import com.primehaven.payment.client.PropertyClient;
import com.primehaven.payment.client.PropertyDto;
import com.primehaven.payment.config.ResourceNotFoundException;
import com.primehaven.payment.dto.PaymentRequest;
import com.primehaven.payment.entity.Payment;
import com.primehaven.payment.entity.PaymentMethod;
import com.primehaven.payment.entity.PaymentStatus;
import com.primehaven.payment.repository.PaymentRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PropertyClient propertyClient;

    public PaymentService(PaymentRepository paymentRepository, PropertyClient propertyClient) {
        this.paymentRepository = paymentRepository;
        this.propertyClient = propertyClient;
    }

    public Payment pay(PaymentRequest request, String username, String bearerToken) {
        // Payment -> Property: the property must exist and still be available
        PropertyDto property = propertyClient.getProperty(request.getPropertyId(), bearerToken);
        if (property == null) {
            throw new IllegalArgumentException("Property not found: " + request.getPropertyId());
        }
        if (!"AVAILABLE".equals(property.getStatus())) {
            throw new IllegalArgumentException("Property is not available for payment (status: " + property.getStatus() + ")");
        }
        if (property.getPrice() != null && request.getAmount() > property.getPrice()) {
            throw new IllegalArgumentException("Amount exceeds the property price");
        }

        Payment payment = new Payment();
        payment.setUserId(username);
        payment.setPropertyId(request.getPropertyId());
        payment.setAmount(request.getAmount());
        payment.setMethod(request.getMethod());
        payment.setTransactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());

        String card = request.getCardNumber();
        if (request.getMethod() == PaymentMethod.CARD && card != null) {
            payment.setCardLast4(card.substring(card.length() - 4));
        }

        // Simulated payment gateway: a card ending in 0000 is declined
        boolean declined = request.getMethod() == PaymentMethod.CARD && card != null && card.endsWith("0000");
        if (declined) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Card declined by issuer (simulated)");
        } else {
            payment.setStatus(PaymentStatus.SUCCESS);
        }
        return paymentRepository.save(payment);
    }

    public Payment refund(Long id) {
        Payment payment = findById(id);
        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            throw new IllegalArgumentException("Only successful payments can be refunded (current status: " + payment.getStatus() + ")");
        }
        payment.setStatus(PaymentStatus.REFUNDED);
        return paymentRepository.save(payment);
    }

    public List<Payment> findAll() {
        return paymentRepository.findAll();
    }

    public List<Payment> findByUser(String username) {
        return paymentRepository.findByUserId(username);
    }

    public Payment findById(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + id));
    }
}

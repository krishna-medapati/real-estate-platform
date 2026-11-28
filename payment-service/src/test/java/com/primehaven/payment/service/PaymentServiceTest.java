package com.primehaven.payment.service;

import com.primehaven.payment.client.PropertyClient;
import com.primehaven.payment.client.PropertyDto;
import com.primehaven.payment.config.ResourceNotFoundException;
import com.primehaven.payment.dto.PaymentRequest;
import com.primehaven.payment.entity.Payment;
import com.primehaven.payment.entity.PaymentMethod;
import com.primehaven.payment.entity.PaymentStatus;
import com.primehaven.payment.repository.PaymentRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock PaymentRepository paymentRepository;
    @Mock PropertyClient propertyClient;
    @InjectMocks PaymentService service;

    private PropertyDto property(String status, Double price) {
        PropertyDto p = new PropertyDto();
        p.setPropertyId(1L);
        p.setStatus(status);
        p.setPrice(price);
        return p;
    }

    private PaymentRequest request(PaymentMethod method, double amount, String card) {
        PaymentRequest r = new PaymentRequest();
        r.setPropertyId(1L);
        r.setAmount(amount);
        r.setMethod(method);
        r.setCardNumber(card);
        return r;
    }

    private Payment payment(PaymentStatus status) {
        Payment p = new Payment();
        p.setPaymentId(5L);
        p.setStatus(status);
        return p;
    }

    // ---------- positive cases ----------

    @Test
    void pay_validCard_savesSuccessfulPayment() {
        when(propertyClient.getProperty(1L, "Bearer t")).thenReturn(property("AVAILABLE", 900000.0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        Payment result = service.pay(request(PaymentMethod.CARD, 50000, "4111111111111111"), "client1", "Bearer t");

        assertThat(result.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(result.getUserId()).isEqualTo("client1");
        assertThat(result.getCardLast4()).isEqualTo("1111");
        assertThat(result.getTransactionRef()).startsWith("TXN-");
    }

    @Test
    void pay_upi_needsNoCardAndSucceeds() {
        when(propertyClient.getProperty(1L, "Bearer t")).thenReturn(property("AVAILABLE", 900000.0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        Payment result = service.pay(request(PaymentMethod.UPI, 1000, null), "client1", "Bearer t");

        assertThat(result.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(result.getCardLast4()).isNull();
    }

    @Test
    void refund_successfulPayment_becomesRefunded() {
        when(paymentRepository.findById(5L)).thenReturn(Optional.of(payment(PaymentStatus.SUCCESS)));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(service.refund(5L).getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    }

    // ---------- negative cases ----------

    @Test
    void pay_cardEndingZeros_isDeclined() {
        when(propertyClient.getProperty(1L, "Bearer t")).thenReturn(property("AVAILABLE", 900000.0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        Payment result = service.pay(request(PaymentMethod.CARD, 50000, "4000000000000000"), "client1", "Bearer t");

        assertThat(result.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(result.getFailureReason()).contains("declined");
    }

    @Test
    void pay_propertyNotAvailable_throwsAndSavesNothing() {
        when(propertyClient.getProperty(1L, "Bearer t")).thenReturn(property("SOLD", 900000.0));

        assertThatThrownBy(() -> service.pay(request(PaymentMethod.UPI, 1000, null), "c", "Bearer t"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not available");
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void pay_amountAbovePrice_throwsAndSavesNothing() {
        when(propertyClient.getProperty(1L, "Bearer t")).thenReturn(property("AVAILABLE", 1000.0));

        assertThatThrownBy(() -> service.pay(request(PaymentMethod.UPI, 5000, null), "c", "Bearer t"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds");
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void pay_propertyMissing_propagates404AndSavesNothing() {
        when(propertyClient.getProperty(1L, "Bearer t")).thenThrow(
                HttpClientErrorException.create(HttpStatus.NOT_FOUND, "nf", HttpHeaders.EMPTY, null, null));

        assertThatThrownBy(() -> service.pay(request(PaymentMethod.UPI, 1000, null), "c", "Bearer t"))
                .isInstanceOf(HttpClientErrorException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void refund_failedPayment_isRejected() {
        when(paymentRepository.findById(5L)).thenReturn(Optional.of(payment(PaymentStatus.FAILED)));

        assertThatThrownBy(() -> service.refund(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Only successful");
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void findById_missing_throwsNotFound() {
        when(paymentRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- request validation ----------

    @Test
    void request_negativeAmountAndMissingFields_failValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        PaymentRequest bad = new PaymentRequest();
        bad.setAmount(-5.0);

        assertThat(validator.validate(bad)).hasSize(3); // propertyId null, amount negative, method null
    }

    @Test
    void request_shortCardNumber_failsValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertThat(validator.validate(request(PaymentMethod.CARD, 100, "1234"))).hasSize(1);
        assertThat(validator.validate(request(PaymentMethod.CARD, 100, "4111111111111111"))).isEmpty();
    }
}

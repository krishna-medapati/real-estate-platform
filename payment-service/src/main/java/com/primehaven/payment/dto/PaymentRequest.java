package com.primehaven.payment.dto;

import com.primehaven.payment.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public class PaymentRequest {

    @NotNull
    private Long propertyId;

    @NotNull
    @Positive
    private Double amount;

    @NotNull
    private PaymentMethod method;

    /** Optional, only used for CARD. Never stored in full. */
    @Pattern(regexp = "^\\d{12,19}$")
    private String cardNumber;

    public Long getPropertyId() { return propertyId; }
    public void setPropertyId(Long propertyId) { this.propertyId = propertyId; }
    public Double getAmount() { return amount; }
    public void setAmount(Double amount) { this.amount = amount; }
    public PaymentMethod getMethod() { return method; }
    public void setMethod(PaymentMethod method) { this.method = method; }
    public String getCardNumber() { return cardNumber; }
    public void setCardNumber(String cardNumber) { this.cardNumber = cardNumber; }
}

package com.example.BookMyMovie.Payments;

import com.example.BookMyMovie.Entity.Ticket;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Document(collection = "payments")
public class Payment {

    @Id
    private String razorpayOrderId;

    @Indexed
    private String userId;

    private String razorpayPaymentId;
    private String status; // CREATED, PAID, FAILED
    private String currency;
    private long amountPaise;
    private Ticket bookingDetails;
    private String ticketId;
    private Instant createdAt;
    private Instant updatedAt;
}

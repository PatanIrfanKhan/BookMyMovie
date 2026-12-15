package com.example.BookMyMovie.Controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/BookTickets")
public class BookTicketsController {

    /**
     * Ticket creation is performed by PaymentController after Razorpay confirms a captured payment.
     * Keeping this legacy route closed prevents bypassing payment verification.
     */
    @PostMapping
    public ResponseEntity<?> createTicket() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body("Create a Razorpay order and verify payment before ticket creation.");
    }
}

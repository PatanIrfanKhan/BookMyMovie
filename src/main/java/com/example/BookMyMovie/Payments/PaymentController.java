package com.example.BookMyMovie.Payments;

import com.example.BookMyMovie.Entity.Ticket;
import com.example.BookMyMovie.Entity.User;
import com.example.BookMyMovie.Service.BookTicketService;
import com.example.BookMyMovie.Service.UserService;
import com.example.BookMyMovie.Utilities.JWTUtilities;
import com.razorpay.RazorpayException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/razorpay")
public class PaymentController {

    private final RazorPayService razorPayService;
    private final PaymentRepository paymentRepository;
    private final JWTUtilities jwtUtilities;
    private final UserService userService;
    private final BookTicketService bookTicketService;
    private final KafkaTemplate<String, Ticket> kafkaTemplate;

    public PaymentController(RazorPayService razorPayService,
                             PaymentRepository paymentRepository,
                             JWTUtilities jwtUtilities,
                             UserService userService,
                             BookTicketService bookTicketService,
                             KafkaTemplate<String, Ticket> kafkaTemplate) {
        this.razorPayService = razorPayService;
        this.paymentRepository = paymentRepository;
        this.jwtUtilities = jwtUtilities;
        this.userService = userService;
        this.bookTicketService = bookTicketService;
        this.kafkaTemplate = kafkaTemplate;
    }

    @PostMapping("/orders")
    public ResponseEntity<?> createOrder(@RequestHeader("Authorization") String authorization,
                                         @RequestBody Ticket booking) {
        try {
            String userId = authenticatedUserId(authorization);
            RazorPayService.CreatedOrder created = razorPayService.createOrder(booking, userId);
            paymentRepository.save(created.payment());

            return ResponseEntity.ok(Map.of(
                    "keyId", created.keyId(),
                    "orderId", created.orderId(),
                    "amount", created.amountPaise(),
                    "currency", created.currency()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (RazorpayException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", "Could not create Razorpay order"));
        }
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verifyPayment(@RequestHeader("Authorization") String authorization,
                                          @RequestBody VerifyPaymentRequest request) {
        try {
            String userId = authenticatedUserId(authorization);
            Payment payment = paymentRepository.findById(request.orderId()).orElse(null);
            if (payment == null || !userId.equals(payment.getUserId())) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Payment order not found"));
            }

            if ("PAID".equals(payment.getStatus())) {
                Ticket existingTicket = bookTicketService.getTicketDetailsById(payment.getTicketId());
                return ResponseEntity.ok(existingTicket);
            }

            if (request.paymentId() == null || request.signature() == null
                    || !razorPayService.verifyPaymentSignature(payment, request.paymentId(), request.signature())) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(Map.of("error", "Payment verification failed"));
            }

            User user = userService.getUserById(userId);
            if (user == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "User not found"));
            }

            Ticket ticket = payment.getBookingDetails();
            ticket.setAmount(payment.getAmountPaise() / 100.0);
            ticket.setTicketstatus("CONFIRMED");
            Ticket savedTicket = bookTicketService.createTicket(userId, ticket);

            payment.setRazorpayPaymentId(request.paymentId());
            payment.setTicketId(savedTicket.getTicketid());
            payment.setStatus("PAID");
            payment.setUpdatedAt(java.time.Instant.now());
            paymentRepository.save(payment);

            kafkaTemplate.send("Ticket-Booking-Details", user.getEmail(), savedTicket);
            return ResponseEntity.ok(savedTicket);
        } catch (RazorpayException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", "Could not verify payment with Razorpay"));
        }
    }

    private String authenticatedUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new IllegalArgumentException("A valid bearer token is required");
        }
        String username = jwtUtilities.extractUserName(authorization.substring(7));
        User user = userService.getUserByName(username);
        if (user == null) {
            throw new IllegalArgumentException("Authenticated user was not found");
        }
        return user.getId();
    }

    public record VerifyPaymentRequest(String orderId, String paymentId, String signature) { }
}

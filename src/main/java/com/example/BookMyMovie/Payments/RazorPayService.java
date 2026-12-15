package com.example.BookMyMovie.Payments;

import com.example.BookMyMovie.Entity.Ticket;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class RazorPayService {

    private final String keyId;
    private final String keySecret;
    private final long ticketPricePaise;

    public RazorPayService(
            @Value("${razorpay.api.key}") String keyId,
            @Value("${razorpay.api.secret}") String keySecret,
            @Value("${bookmymovie.ticket-price-paise:20000}") long ticketPricePaise) {
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.ticketPricePaise = ticketPricePaise;
    }

    public CreatedOrder createOrder(Ticket booking, String userId) throws RazorpayException {
        int seatCount = countSeats(booking.getSeats());
        long amountPaise = Math.multiplyExact(ticketPricePaise, seatCount);

        RazorpayClient client = new RazorpayClient(keyId, keySecret);
        JSONObject request = new JSONObject();
        request.put("amount", amountPaise);
        request.put("currency", "INR");
        request.put("receipt", "bm-" + java.util.UUID.randomUUID());

        Order order = client.orders.create(request);
        String orderId = order.get("id").toString();

        Ticket bookingDetails = new Ticket();
        bookingDetails.setLocationname(booking.getLocationname());
        bookingDetails.setAddress(booking.getAddress());
        bookingDetails.setMoviename(booking.getMoviename());
        bookingDetails.setTheatrename(booking.getTheatrename());
        bookingDetails.setShowtime(booking.getShowtime());
        bookingDetails.setSeats(booking.getSeats());
        bookingDetails.setAmount(amountPaise / 100.0);
        bookingDetails.setTicketstatus("CONFIRMED");

        Payment payment = Payment.builder()
                .razorpayOrderId(orderId)
                .userId(userId)
                .status("CREATED")
                .currency("INR")
                .amountPaise(amountPaise)
                .bookingDetails(bookingDetails)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        return new CreatedOrder(payment, orderId, amountPaise, "INR", keyId);
    }

    public boolean verifyPaymentSignature(Payment expected, String paymentId, String signature)
            throws RazorpayException {
        JSONObject attributes = new JSONObject();
        attributes.put("razorpay_order_id", expected.getRazorpayOrderId());
        attributes.put("razorpay_payment_id", paymentId);
        attributes.put("razorpay_signature", signature);
        if (!Utils.verifyPaymentSignature(attributes, keySecret)) {
            return false;
        }

        com.razorpay.Payment razorpayPayment = new RazorpayClient(keyId, keySecret).payments.fetch(paymentId);
        return expected.getRazorpayOrderId().equals(razorpayPayment.get("order_id").toString())
                && expected.getAmountPaise() == Long.parseLong(razorpayPayment.get("amount").toString())
                && expected.getCurrency().equalsIgnoreCase(razorpayPayment.get("currency").toString())
                && "captured".equalsIgnoreCase(razorpayPayment.get("status").toString());
    }

    private int countSeats(String seats) {
        if (seats == null || seats.isBlank()) {
            throw new IllegalArgumentException("At least one seat is required");
        }
        int count = seats.contains("-") ? seats.substring(seats.indexOf('-') + 1).split(",").length : seats.split(",").length;
        if (count < 1 || count > 10) {
            throw new IllegalArgumentException("Select between 1 and 10 seats per booking");
        }
        return count;
    }

    public record CreatedOrder(Payment payment, String orderId, long amountPaise, String currency, String keyId) { }
}

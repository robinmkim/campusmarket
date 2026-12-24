package com.example.campusmarket.realtime;

import com.example.campusmarket.auth.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class TicketController {
    record TicketResponse(String ticket) {}

    private final TicketService tickets;

    TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    /** Then connect to {@code /ws?ticket=...} within the ticket's lifetime (30 seconds by default). */
    @PostMapping("/ws-tickets")
    @ResponseStatus(HttpStatus.CREATED)
    TicketResponse issue(CurrentUser me) {
        return new TicketResponse(tickets.issue(me));
    }
}

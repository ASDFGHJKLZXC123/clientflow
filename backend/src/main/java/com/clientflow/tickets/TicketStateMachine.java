package com.clientflow.tickets;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public class TicketStateMachine {

    private static final Map<TicketStatus, Set<TicketStatus>> TRANSITIONS =
            new EnumMap<>(TicketStatus.class);

    static {
        TRANSITIONS.put(TicketStatus.NEW, EnumSet.of(TicketStatus.TRIAGED));
        TRANSITIONS.put(TicketStatus.ASSIGNED, EnumSet.of(TicketStatus.IN_PROGRESS));
        TRANSITIONS.put(TicketStatus.IN_PROGRESS, EnumSet.of(
                TicketStatus.READY_FOR_REVIEW, TicketStatus.BLOCKED, TicketStatus.WAITING_ON_CLIENT));
        TRANSITIONS.put(TicketStatus.BLOCKED, EnumSet.of(TicketStatus.IN_PROGRESS));
        TRANSITIONS.put(TicketStatus.WAITING_ON_CLIENT, EnumSet.of(TicketStatus.IN_PROGRESS));
        TRANSITIONS.put(TicketStatus.READY_FOR_REVIEW, EnumSet.of(TicketStatus.RESOLVED));
        TRANSITIONS.put(TicketStatus.RESOLVED, EnumSet.of(TicketStatus.CLOSED));
    }

    private TicketStateMachine() {}

    public static boolean isAllowed(TicketStatus from, TicketStatus to) {
        Set<TicketStatus> allowed = TRANSITIONS.get(from);
        return allowed != null && allowed.contains(to);
    }
}

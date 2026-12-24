package com.example.campusmarket.realtime;

import java.util.Set;
import java.util.UUID;

/** Something these users should hear about if they are connected. Publish it with ApplicationEventPublisher. */
public record RealtimeEvent(Set<UUID> recipients, String type, Object data) {}

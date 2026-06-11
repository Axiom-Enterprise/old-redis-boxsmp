package com.boxsmp.api.event;

import com.boxsmp.api.box.Box;
import org.bukkit.event.HandlerList;

import java.util.UUID;

public final class BoxCreateEvent extends BoxEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID owner;

    public BoxCreateEvent(Box box, UUID owner) {
        super(box);
        this.owner = owner;
    }

    public UUID owner() {
        return owner;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}

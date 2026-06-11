package com.boxsmp.api.event;

import com.boxsmp.api.box.Box;
import org.bukkit.event.HandlerList;

public final class BoxResetEvent extends BoxEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public BoxResetEvent(Box box) {
        super(box);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}

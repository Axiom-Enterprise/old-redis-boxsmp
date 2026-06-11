package com.boxsmp.api.event;

import com.boxsmp.api.box.Box;
import org.bukkit.event.HandlerList;

public final class BoxExpandEvent extends BoxEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int previousLevel;
    private final int newLevel;

    public BoxExpandEvent(Box box, int previousLevel, int newLevel) {
        super(box);
        this.previousLevel = previousLevel;
        this.newLevel = newLevel;
    }

    public int previousLevel() {
        return previousLevel;
    }

    public int newLevel() {
        return newLevel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}

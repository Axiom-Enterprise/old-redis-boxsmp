package com.boxsmp.api.event;

import com.boxsmp.api.box.Box;
import org.bukkit.World;
import org.bukkit.event.HandlerList;

public final class BoxWorldUnloadEvent extends BoxEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final World world;

    public BoxWorldUnloadEvent(Box box, World world) {
        super(box);
        this.world = world;
    }

    public World world() {
        return world;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}

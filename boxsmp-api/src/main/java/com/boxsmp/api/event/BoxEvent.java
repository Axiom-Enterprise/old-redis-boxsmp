package com.boxsmp.api.event;

import com.boxsmp.api.box.Box;
import org.bukkit.event.Event;

import java.util.Objects;

public abstract class BoxEvent extends Event {

    private final Box box;

    protected BoxEvent(Box box) {
        super(false);
        this.box = Objects.requireNonNull(box, "box");
    }

    public Box box() {
        return box;
    }
}

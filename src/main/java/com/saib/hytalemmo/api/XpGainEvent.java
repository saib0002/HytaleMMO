package com.saib.hytalemmo.api;

import com.hypixel.hytale.event.ICancellable;
import com.hypixel.hytale.event.IEvent;

import java.util.UUID;

/**
 * Fired on the Hytale event bus before XP is added. Listeners may change the amount or cancel it.
 *
 * <pre>{@code
 * getEventRegistry().registerGlobal(XpGainEvent.class, e -> {
 *     if (e.getSkill().equals("mining")) e.setAmount(e.getAmount() * 2);
 * });
 * }</pre>
 */
public class XpGainEvent implements IEvent<Void>, ICancellable {

    private final UUID player;
    private final String skill;
    private final XpSource source;
    private final String detail;
    private double amount;
    private boolean cancelled;

    public XpGainEvent(UUID player, String skill, double amount, XpSource source, String detail) {
        this.player = player;
        this.skill = skill;
        this.amount = amount;
        this.source = source;
        this.detail = detail;
    }

    public UUID getPlayer() {
        return player;
    }

    public String getSkill() {
        return skill;
    }

    public XpSource getSource() {
        return source;
    }

    /** Free text about the cause, e.g. the block or item id, or the calling mod's name. */
    public String getDetail() {
        return detail;
    }

    public double getAmount() {
        return amount;
    }

    public void setAmount(double amount) {
        this.amount = amount;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }
}

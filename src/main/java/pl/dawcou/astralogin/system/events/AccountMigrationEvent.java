package pl.dawcou.astralogin.system.events;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

public class AccountMigrationEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    private final UUID oldUUID;
    private final UUID newUUID;

    public AccountMigrationEvent(UUID oldUUID, UUID newUUID) {
        this.oldUUID = oldUUID;
        this.newUUID = newUUID;
    }

    public UUID getOldUUID() {
        return oldUUID;
    }

    public UUID getNewUUID() {
        return newUUID;
    }
}
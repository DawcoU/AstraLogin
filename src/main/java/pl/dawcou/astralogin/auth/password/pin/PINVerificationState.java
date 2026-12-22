package pl.dawcou.astralogin.auth.password.pin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PINVerificationState {

    private enum State {
        VERIFYING,
        RESETTING
    }

    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    public boolean tryBegin(UUID uuid) {
        return states.putIfAbsent(uuid, State.VERIFYING) == null;
    }

    public boolean isVerifying(UUID uuid) {
        return states.get(uuid) == State.VERIFYING;
    }

    public boolean isBusy(UUID uuid) {
        return states.containsKey(uuid);
    }

    public boolean tryBeginReset(UUID uuid) {
        return states.putIfAbsent(uuid, State.RESETTING) == null;
    }

    public void finish(UUID uuid) {
        states.remove(uuid, State.VERIFYING);
    }

    public void finishReset(UUID uuid) {
        states.remove(uuid, State.RESETTING);
    }
}

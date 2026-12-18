package dev.yamiat.stigmas;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server game-time reactivation deadlines; independent of the player entity's lifetime. */
final class StigmaCooldowns {
    private record Key(UUID player, StigmaType type) {}
    private final Map<Key, Long> deadlines = new HashMap<>();

    void start(UUID player, StigmaType type, long now, double seconds) {
        long duration = StigmaRules.cooldownTicks(seconds);
        if (duration > 0) deadlines.merge(new Key(player, type), now + duration, Math::max);
    }

    long remaining(UUID player, StigmaType type, long now) {
        Key key = new Key(player, type);
        Long deadline = deadlines.get(key);
        if (deadline == null) return 0;
        if (now >= deadline) {
            deadlines.remove(key);
            return 0;
        }
        return deadline - now;
    }

    void prune(long now) { deadlines.values().removeIf(deadline -> now >= deadline); }
    void clear() { deadlines.clear(); }
}

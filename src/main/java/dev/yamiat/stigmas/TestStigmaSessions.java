package dev.yamiat.stigmas;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Operator test grants are temporary and completely separate from permanent ownership and energy. */
final class TestStigmaSessions {
    private final Map<UUID, Session> sessions = new HashMap<>();

    static final class Session {
        private final StigmaType type;
        private double energy;

        private Session(StigmaType type, double capacity) {
            this.type = type;
            energy = StigmaRules.clampEnergy(capacity, capacity);
        }

        StigmaType type() { return type; }
        double energy() { return energy; }
        void setEnergy(double value, double capacity) { energy = StigmaRules.clampEnergy(value, capacity); }
    }

    Session get(UUID player) { return sessions.get(player); }
    StigmaType effectiveType(UUID player, StigmaType owned) {
        Session session = get(player);
        return session == null ? owned : session.type();
    }
    void grant(UUID player, StigmaType type, double capacity) {
        sessions.put(player, new Session(type, capacity));
    }
    boolean clear(UUID player) { return sessions.remove(player) != null; }
    void clearAll() { sessions.clear(); }
}

package dev.yamiat.stigmas;

import java.util.Arrays;
import java.util.UUID;

/** Each Stigma has an exclusive, server-persisted owner and independent behavior. */
public enum StigmaType {
    SKYBOUND_ARCHITECT("skybound_architect", "Skybound Architect", "1carus___", UUID.fromString("edf7c299-2047-4937-8d23-4e4ab193c357"));

    public final String id;
    public final String displayName;
    public final String initialUsername;
    public final UUID initialOwner;

    StigmaType(String id, String displayName, String initialUsername, UUID initialOwner) {
        this.id = id;
        this.displayName = displayName;
        this.initialUsername = initialUsername;
        this.initialOwner = initialOwner;
    }

    public static StigmaType byId(String id) {
        return Arrays.stream(values()).filter(type -> type.id.equals(id)).findFirst().orElse(null);
    }
}

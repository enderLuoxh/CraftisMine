package cn.craftismine.rules;

import java.util.*;
import cn.craftismine.api.CraftisMine.*;

public final class Recognition {
    private Recognition() {}
    public static Optional<Identity> match(Map<String,Definition> definitions, String material,
            boolean tagged, String id, Integer revision, boolean alice, boolean kei) {
        if (tagged) {
            var d = id == null ? null : definitions.get(id);
            if (d != null && d.material().equals(material) && revision != null && revision == d.revision())
                return Optional.of(new Identity(id, Origin.PDC, revision));
        } else if ("NETHERITE_HELMET".equals(material) && alice != kei) {
            return Optional.of(new Identity(alice ? "legacy:alice" : "legacy:kei", Origin.LEGACY, 0));
        }
        return Optional.empty();
    }
}

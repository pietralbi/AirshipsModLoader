package aml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Shared preference for ready mods. The resolver still enforces dependency edges. */
public final class LoadOrder {
    private LoadOrder() {}
    public static Comparator<String> read(Path root) throws IOException {
        Path path=root.resolve("load-order.txt");
        Map<String,Integer> rank=new HashMap<>();
        if (Files.exists(path)) {
            for (String line:Files.readAllLines(path,StandardCharsets.UTF_8)) {
                String id=line.trim();
                if (id.matches(Mod.ID)) rank.putIfAbsent(id,rank.size());
            }
        }
        return Comparator.<String>comparingInt(id->rank.getOrDefault(id,Integer.MAX_VALUE))
                .thenComparing(Comparator.naturalOrder());
    }

    public static void save(Path root,List<String> ids) throws IOException {
        Set<String> seen=new HashSet<>();
        for (String id:ids) {
            if (!id.matches(Mod.ID) || !seen.add(id))
                throw new IOException("Resolve invalid or duplicate mod IDs before reordering.");
        }
        Path tmp=Files.createTempFile(root,".order-",".tmp");
        try {
            Files.write(tmp,ids,StandardCharsets.UTF_8);
            Files.move(tmp,root.resolve("load-order.txt"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}

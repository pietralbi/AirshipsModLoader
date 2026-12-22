package example;

import aml.api.*;
import java.io.*;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import org.example.atlas.Library;

public final class Patch implements AirshipsMod {
    public void initialize(final ModContext context) throws IOException {
        final byte[] expected = resource("/example/target.sha256.bin");
        final byte[] replacement = resource("/example/replacement.bin");
        context.register("demo/Target", new ClassFileTransformer() {
            public byte[] transform(ClassLoader loader, String name, Class<?> type,
                                    ProtectionDomain domain, byte[] input) {
                if (!Library.matches(input, expected)) {
                    context.logger().warning("Skipping " + name + " after SHA-256 mismatch");
                    return null;
                }
                // Only replace our own synthetic class. Never distribute game classes.
                return replacement.clone();
            }
        });
    }

    private static byte[] resource(String path) throws IOException {
        try (InputStream in = Patch.class.getResourceAsStream(path)) {
            if (in == null) throw new FileNotFoundException(path);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) != -1;) bytes.write(buffer, 0, n);
            return bytes.toByteArray();
        }
    }
}

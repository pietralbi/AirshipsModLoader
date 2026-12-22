package example;

import aml.api.*;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

public final class Observe implements AirshipsMod {
    public void initialize(final ModContext context) {
        context.register("demo/Target", new ClassFileTransformer() {
            public byte[] transform(ClassLoader loader, String name, Class<?> type,
                                    ProtectionDomain domain, byte[] input) {
                context.logger().info("Observed " + name + " (" + input.length + " bytes)");
                return null;
            }
        });
    }
}

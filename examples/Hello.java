package example;

import aml.api.*;

public final class Hello implements AirshipsMod {
    public void initialize(ModContext context) {
        context.logger().info("Hello from AML on " + context.gameVersion());
    }
}

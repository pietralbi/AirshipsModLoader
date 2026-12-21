package fixture;

import aml.api.*;
import java.security.*;
import java.lang.instrument.*;

public class Fixture implements AirshipsMod, ClassFileTransformer {
    public void initialize(ModContext ctx) {
        ctx.register("fixture/Target", this);
        if (ctx.id().equals("broken")) throw new IllegalStateException("test failure");
    }

    public byte[] transform(ClassLoader loader,String name,Class<?> type,ProtectionDomain domain,byte[] b) {
        for(int i=0;i<b.length-2;i++)
            if(b[i]=='X' && b[i+1]=='Y' && b[i+2]=='Z') {
                b[i]='A';
                return b;
            }
        throw new AssertionError();
    }

    public static void main(String[] args) {
        if (!Target.value().equals(args[0])) throw new AssertionError(Target.value());
    }
}

class Target {
    static String value() { return "XYZ"; }
}

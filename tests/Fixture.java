package fixture;

import aml.api.*;
import java.security.*;
import java.lang.instrument.*;

public class Fixture implements AirshipsMod, ClassFileTransformer {
    private String id;

    public void initialize(ModContext ctx) throws Exception {
        id=ctx.id();
        if ("second".equals(id)) {
            ctx.register("fixture/Early", this);
            Class.forName("fixture.Early");
        }
        ctx.register("fixture/Target", this);
        if (ctx.id().equals("broken")) throw new IllegalStateException("test failure");
    }

    public byte[] transform(ClassLoader loader,String name,Class<?> type,ProtectionDomain domain,byte[] b) {
        switch (id) {
            case "second": b[0]=0; return null;
            case "third": b[0]=0; throw new IllegalStateException("mutation");
            case "fourth": return java.util.Arrays.copyOf(b,b.length-1);
            case "fifth": b[0]=0; return b;
            case "sixth":
                for (int i=0;i<b.length-2;i++)
                    if (b[i]=='A' && b[i+1]=='Y' && b[i+2]=='Z') {
                        b[i+1]='B';
                        return b;
                    }
                throw new AssertionError("previous result lost");
        }
        for(int i=0;i<b.length-2;i++)
            if(b[i]=='X' && b[i+1]=='Y' && b[i+2]=='Z') {
                b[i]='A';
                return b;
            }
        throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        ClassLoader child=new ClassLoader(Fixture.class.getClassLoader()) {};
        if (child.loadClass("fixture.Target")!=Target.class || Target.class.getClassLoader()!=ClassLoader.getSystemClassLoader())
            throw new AssertionError("parent delegation");
        if (!Target.value().equals(args[0])) throw new AssertionError(Target.value());
    }
}

class Target {
    static String value() { return "XYZ"; }
}

class Early {}

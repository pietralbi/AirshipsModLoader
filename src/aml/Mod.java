package aml;

import java.io.*;
import java.util.*;
import java.util.jar.*;
import java.nio.charset.StandardCharsets;

final class Mod {
    final File file;
    final Properties data = new Properties();
    final String id, entry;
    final Set<String> requires, optional, conflicts;
    static final String ID = "[a-z][a-z0-9_-]{0,62}";

    Mod(File jar) throws IOException {
        file = jar;
        try (JarFile jf = new JarFile(jar)) {
            JarEntry e = jf.getJarEntry("aml.properties");
            if (e == null || e.getSize() < 1 || e.getSize() > 16384)
                throw new IOException("missing or oversized aml.properties");
            if (jf.getManifest()!=null && jf.getManifest().getMainAttributes().getValue("Class-Path")!=null)
                throw new IOException("manifest Class-Path forbidden");
            try (Reader r = new InputStreamReader(jf.getInputStream(e), StandardCharsets.UTF_8)) {
                data.load(r);
            }
            id = field("id", ID);
            entry = field("entrypoint","[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)+");
            if (jf.getEntry(entry.replace('.','/')+".class")==null) throw new IOException("missing entrypoint");
        }
        field("name","\\S.*");
        field("version","[0-9]+\\.[0-9]+\\.[0-9]+");
        field("api","0\\.1");
        requires = list("requires",ID);
        optional = list("optional",ID);
        conflicts = list("conflicts",ID);
        list("games","[0-9]+(\\.[0-9]+)+");
    }

    String field(String key,String regex) {
        String value=data.getProperty(key,"");
        if (!value.matches(regex)) throw new IllegalArgumentException("invalid or incompatible "+key+"="+value);
        return value;
    }

    Set<String> list(String key,String regex) {
        Set<String> values=new TreeSet<>();
        if (!data.getProperty(key,"").isEmpty())
            for (String item:data.getProperty(key).split(",",-1)) {
                if (!item.matches(regex)) throw new IllegalArgumentException("bad "+key);
                values.add(item);
            }
        return values;
    }
}

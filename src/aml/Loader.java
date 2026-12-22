package aml;

import aml.api.*;
import java.io.*;
import java.lang.instrument.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;
import java.util.logging.*;

public final class Loader {
    private static boolean started;
    private final Properties config = new Properties();
    private final Logger log = Logger.getLogger("aml");
    private final Map<String,List<Hook>> hooks = new HashMap<>();
    private final Path home;
    private String game = "unknown";

    public static synchronized void premain(String args, Instrumentation inst) {
        if (started) return;
        started=true;
        try {
            Path jar=Paths.get(Loader.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            new Loader(jar.getParent()).start(inst);
        } catch (Throwable failure) {
            System.err.println("AML startup failed: "+failure);
        }
    }

    Loader(Path home) { this.home=home; }

    private void start(Instrumentation inst) throws Exception {
        Path settings=home.resolve("aml.properties");
        if (Files.exists(settings)) try (InputStream in=Files.newInputStream(settings)) { config.load(in); }
        if (!enabled("enabled") || Files.exists(home.resolve("safe-mode"))) {
            saveReport();
            return;
        }
        Path logs=Files.createDirectories(home.resolve("logs"));
        FileHandler handler=new FileHandler(logs.resolve("aml-%g.log").toString(),524288,5,true);
        handler.setFormatter(new SimpleFormatter());
        log.addHandler(handler);
        log.setUseParentHandlers(false);
        log.setLevel(Level.parse(config.getProperty("level","INFO")));
        log.info("AML 0.1.7 startup");
        try {
            Plan plan=new Plan(home,config);
            plan.scan();
            if (plan.pending.isEmpty()) {
                plan.issues.forEach((key,msg)->log.warning(key+" "+msg));
                return;
            }
            for (String part:new String[]{"asplit-A.zip","asplit-B.zip"})
                if (new File(part).isFile()) inst.appendToSystemClassLoaderSearch(new JarFile(part));
            game=Plan.identify(ClassLoader.getSystemResourceAsStream("com/zarkonnen/airships/Main.class"));
            log.info("Game fingerprint: "+game);
            plan.resolve(game);
            plan.issues.forEach((key,msg)->log.warning(key+" "+msg));
            resolve(plan,inst);
        } catch (Throwable t) { log.log(Level.SEVERE,"Startup failed",t); }
        finally { saveReport(); }
    }

    boolean enabled(String key) { return Boolean.parseBoolean(config.getProperty(key,"true")); }

    private final Properties report=new Properties();

    private void saveReport() {
        try {
            Path file=home.resolve("last-load.properties");
            Path tmp=Files.createTempFile(home,".last-load-",".tmp");
            try {
                try (OutputStream out=Files.newOutputStream(tmp)) { report.store(out,"Last AML initialization"); }
                Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(tmp); }
        } catch (IOException e) { log.warning("Cannot save load report: "+e); }
    }

    private void resolve(Plan plan,Instrumentation inst) {
        Set<String> ready=new HashSet<>();
        for (Mod next:plan.ordered) {
            if (!ready.containsAll(next.requires)) {
                report.setProperty("failure."+next.id,"Dependency failed");
                log.warning(next.id+" missing or failed dependency from "+next.requires);
                continue;
            }
            try {
                Path dir=Files.createDirectories(home.resolve("config").resolve(next.id));
                inst.appendToSystemClassLoaderSearch(new JarFile(next.file));
                Class<?> type=Class.forName(next.entry,false,ClassLoader.getSystemClassLoader());
                if (!Files.isSameFile(Paths.get(type.getProtectionDomain().getCodeSource().getLocation().toURI()),next.file.toPath()))
                    throw new IOException("entrypoint collision");
                Context ctx=new Context(next.id,dir);
                ((AirshipsMod)type.getDeclaredConstructor().newInstance()).initialize(ctx);
                ctx.commit();
                ready.add(next.id);
                report.setProperty("order."+next.id,Integer.toString(ready.size()));
                log.info("Loaded "+next.id+" "+next.data.getProperty("version"));
            } catch (Throwable failure) {
                report.setProperty("failure."+next.id,"Initialization failed");
                log.log(Level.SEVERE,"Failed "+next.id,failure);
            }
        }
        if (hooks.isEmpty()) return;
        // Snapshot immediately before registration. Concurrent definitions can race this check.
        try {
            for (Class<?> loaded:inst.getAllLoadedClasses()) {
                String name=loaded.getName().replace('.','/');
                List<Hook> list=hooks.get(name);
                if (list!=null) for (Hook hook:list)
                    log.warning(hook.id+" missed "+name+" already loaded before dispatcher registration");
            }
        } catch (RuntimeException e) { log.warning("Cannot check loaded targets: "+e); }
        inst.addTransformer(new Dispatcher());
    }

    private static final class Hook {
        final String id;
        final ClassFileTransformer fn;
        Hook(String id,ClassFileTransformer fn) { this.id=id; this.fn=fn; }
    }

    private final class Context implements ModContext {
        final String id;
        final Path dir;
        final Map<String,Hook> staged=new LinkedHashMap<>();
        Context(String id,Path dir) { this.id=id; this.dir=dir; }
        public String id() { return id; }
        public Path configDirectory() { return dir; }
        public Logger logger() { return Logger.getLogger("aml."+id); }
        public String gameVersion() { return game; }
        public void register(String target,ClassFileTransformer fn) {
            if (!target.matches("[\\w$/]+") || staged.containsKey(target)) throw new IllegalArgumentException(target);
            staged.put(target,new Hook(id,Objects.requireNonNull(fn)));
        }
        void commit() {
            staged.forEach((name,hook)->{
                List<Hook> list=hooks.computeIfAbsent(name,k->new ArrayList<>());
                for (Hook other:list) {
                    log.warning("Overlapping target "+name+" "+other.id+" and "+id);
                    report.merge("overlap."+id,other.id+" ("+name+")",(a,b)->a+", "+b);
                    report.merge("overlap."+other.id,id+" ("+name+")",(a,b)->a+", "+b);
                }
                list.add(hook);
                log.fine(id+" registered "+name);
            });
        }
    }

    private final class Dispatcher implements ClassFileTransformer {
        public byte[] transform(ClassLoader loader,String name,Class<?> type,ProtectionDomain domain,byte[] input) {
            List<Hook> list=hooks.get(name);
            if (list==null) return null;
            if (log.isLoggable(Level.FINE)) try {
                CodeSource source=domain==null ? null : domain.getCodeSource();
                String defining=loader==null ? "bootstrap" :
                    loader.getClass().getName()+"@"+Integer.toHexString(System.identityHashCode(loader));
                log.fine(name+" loader="+defining+" source="+(source==null ? null : source.getLocation()));
            } catch (RuntimeException e) { log.fine("Cannot describe "+name+": "+e); }
            byte[] bytes=input;
            for (Hook hook:list) try {
                byte[] result=hook.fn.transform(loader,name,type,domain,bytes.clone());
                if (result==null) { log.info(hook.id+" declined "+name); continue; }
                ClassFile.check(result,name);
                bytes=result.clone();
                log.info(hook.id+" transformed "+name);
            } catch (Throwable t) { log.log(Level.SEVERE,hook.id+" failed on "+name,t); }
            return bytes==input ? null : bytes;
        }
    }
}

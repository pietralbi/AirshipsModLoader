package aml;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;

/** Shared metadata-only resolver. No mod classes are loaded here. */
public final class Plan {
    final Path root;
    final Properties config;
    final Map<String,Mod> pending;
    final List<Mod> ordered=new ArrayList<>();
    final Map<String,String> issues=new LinkedHashMap<>();
    private final Map<String,Integer> positions=new HashMap<>();
    private final Properties last=new Properties();
    private Integer loadedLastLaunch;
    public Integer loadedLastLaunch() { return loadedLastLaunch; }
    private String paused;

    Plan(Path root,Properties config) {
        this.root=root;
        this.config=config;
        Comparator<String> order;
        try { order=LoadOrder.read(root); }
        catch (IOException e) {
            issues.put("","Cannot read priority. Using default order.");
            order=Comparator.naturalOrder();
        }
        pending=new TreeMap<>(order);
    }

    static String identify(InputStream resource) throws Exception {
        try (InputStream in=resource) {
            if (in==null) return "unknown";
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            byte[] buf=new byte[8192];
            for (int n;(n=in.read(buf))!=-1;) digest.update(buf,0,n);
            String hash=new java.math.BigInteger(1,digest.digest()).toString(16);
            return hash.equals("47e05076f9eb7eaf75f8df5516e6a9b21c53eda484c88dc1e941b209ce25487c")
                    ? "1.2.15.3" : "unknown";
        }
    }


    private boolean enabled(String key) {
        return Boolean.parseBoolean(config.getProperty(key,"true"));
    }

    private void issue(String key,String text) {
        issues.merge(key,text,(a,b)->a+"; "+b);
    }

    void scan() throws IOException {
        Set<String> duplicates=new HashSet<>();
        Path dir=root.resolve("mods");
        if (!Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> entries=Files.newDirectoryStream(dir)) {
            for (Path file:entries) {
                String name=file.getFileName().toString();
                if (!name.endsWith(".jar")) continue;
                if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) {
                    issue(name,"Not a regular file");
                    continue;
                }
                try {
                    Mod mod=new Mod(file.toFile());
                    if (!enabled("mod."+mod.id)) { issue(mod.id,"Disabled in config"); continue; }
                    if (pending.put(mod.id,mod)!=null) duplicates.add(mod.id);
                } catch (Exception e) { issue(name,"Skipping "+name+": "+e.getMessage()); }
            }
        }
        for (String id:duplicates) {
            pending.remove(id);
            issue(id,"Duplicate ID");
        }
    }

    void resolve(String game) {
        Set<String> rejected=new HashSet<>();
        for (Mod m:pending.values()) {
            Set<String> games=m.list("games","[0-9.]+");
            if (!games.isEmpty() && !games.contains(game)) {
                issue(m.id,"Game mismatch: needs "+games+", found "+game);
                if (enabled("strict")) rejected.add(m.id);
            }
            for (String id:m.conflicts) if (pending.containsKey(id)) {
                issue(m.id,"Declared conflict: "+id);
                issue(id,"Declared conflict: "+m.id);
                rejected.add(m.id);
                rejected.add(id);
            }
        }
        pending.keySet().removeAll(rejected);
        while (!pending.isEmpty()) {
            Mod next=null;
            for (Mod m:pending.values()) {
                if (!Collections.disjoint(m.requires,pending.keySet())) continue;
                if (next==null) next=m;
                if (Collections.disjoint(m.optional,pending.keySet())) { next=m; break; }
            }
            if (next==null) {
                for (String id:pending.keySet()) issue(id,"Dependency cycle or blocked by cycle");
                break;
            }
            pending.remove(next.id);
            Set<String> missing=new TreeSet<>(next.requires);
            missing.removeAll(positions.keySet());
            if (!missing.isEmpty()) {
                issue(next.id,"Missing or blocked: "+String.join(", ",missing));
                continue;
            }
            ordered.add(next);
            positions.put(next.id,ordered.size());
        }
    }

    public static Plan preview(Path root,Path game,boolean attached) throws Exception {
        Properties config=new Properties();
        Path settings=root.resolve("aml.properties");
        if (Files.exists(settings)) try(InputStream in=Files.newInputStream(settings)) { config.load(in); }
        Plan plan=new Plan(root,config);
        Path history=root.resolve("last-load.properties");
        if (Files.exists(history)) try (InputStream in=Files.newInputStream(history)) {
            plan.last.load(in);
            Set<Integer> positions=new HashSet<>();
            for (String key:plan.last.stringPropertyNames()) {
                if (!key.startsWith("order.")) continue;
                int position=Integer.parseInt(plan.last.getProperty(key));
                if (position<1 || key.length()==6 || !positions.add(position))
                    throw new IllegalArgumentException("Invalid load order");
            }
            plan.loadedLastLaunch=positions.size();
        } catch (IOException | IllegalArgumentException invalidReport) {
            // Historical diagnostics must not block planning the next launch.
            plan.last.clear();
        }
        if (!attached) plan.paused="Loader inactive";
        else if (Files.exists(root.resolve("safe-mode"))) plan.paused="Safe mode";
        else if (!plan.enabled("enabled")) plan.paused="Disabled in config";
        plan.scan();
        String version="unknown";
        for (String part:new String[]{"asplit-A.zip","asplit-B.zip"}) {
            try (JarFile jar=new JarFile(game.resolve(part).toFile())) {
                JarEntry e=jar.getJarEntry("com/zarkonnen/airships/Main.class");
                if (e!=null) { version=identify(jar.getInputStream(e)); break; }
            } catch (IOException ignored) { /* Unknown fingerprint, strict mode applies. */ }
        }
        plan.resolve(version);
        return plan;
    }

    public String next(String id) {
        return paused==null && positions.containsKey(id)?positions.get(id).toString():"-";
    }

    /** Return the first dependency edge that this move would reverse. */
    public String constraint(List<String> requested) {
        for (Mod mod:ordered) {
            Set<String> dependencies=new TreeSet<>(mod.requires);
            dependencies.addAll(mod.optional);
            for (String id:dependencies) {
                if (positions.containsKey(id) && positions.get(id)<positions.get(mod.id)
                        && requested.indexOf(id)>requested.indexOf(mod.id))
                    return mod.id+" depends on "+id+". "+id+" must load first.";
            }
        }
        return null;
    }

    public String detail(String id,String file) {
        String problem=issues.getOrDefault(file,issues.get(id));
        if (problem!=null) {
            if (problem.startsWith("Skipping ")) {
                if (problem.contains("incompatible api=")) return "Unsupported API "+problem.substring(problem.lastIndexOf('=')+1);
                return "Invalid JAR: "+problem.substring(problem.indexOf(": ")+2);
            }
            return problem;
        }
        if (paused!=null) return paused;
        String failure=last.getProperty("failure."+id);
        if (failure!=null) return "Last run: "+failure;
        String overlap=last.getProperty("overlap."+id);
        return overlap==null?"Ready":"Last overlap: "+overlap;
    }
}

package aml;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Inspect local packages as data. Never load a selected class or extract by path. */
public final class ModImport implements AutoCloseable {
    private static final long LIMIT = 64L << 20;
    private final Path folder;
    private final List<Candidate> choices = new ArrayList<>();
    private long remaining = 128L << 20;

    public static final class Candidate {
        private final Mod mod;
        private Candidate(Mod mod) { this.mod = mod; }
        public String id() { return mod.id; }
        public String toString() {
            return mod.data.getProperty("name")+"  "+mod.data.getProperty("version")+"  ("+id()+")";
        }
    }

    public ModImport(Path directory, Path source) throws IOException {
        folder = Files.createDirectories(directory);
        if (Files.isSymbolicLink(folder)) throw new IOException("Linked mods directory.");
        String name=source.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!Files.isRegularFile(source) || Files.size(source)>remaining)
            throw new IOException("Choose a local package up to 128 MiB.");
        try {
            if (name.endsWith(".jar")) {
                inspect(Files.newInputStream(source),false);
            } else if (name.endsWith(".zip")) {
                try (ZipFile zip=new ZipFile(source.toFile())) {
                    if (zip.size()>10000) throw new IOException("Too many archive entries.");
                    if (zip.getEntry("aml.properties")!=null) {
                        inspect(Files.newInputStream(source),false);
                    } else {
                        Enumeration<? extends ZipEntry> entries=zip.entries();
                        int jars=0;
                        while (entries.hasMoreElements()) {
                            ZipEntry entry=entries.nextElement();
                            if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".jar")) continue;
                            if (++jars>64) throw new IOException("Too many JARs in this package.");
                            inspect(zip.getInputStream(entry),true);
                        }
                    }
                }
            } else throw new IOException("Select a JAR or ZIP.");
            if (choices.isEmpty()) throw new IOException("No compatible AML mod found. Check aml.properties and API 0.1.");
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    private void inspect(InputStream input, boolean nested) throws IOException {
        Path tmp=null;
        try (InputStream in=input) {
            tmp=Files.createTempFile(folder,".import-",".tmp");
            try (OutputStream out=Files.newOutputStream(tmp)) {
                byte[] buffer=new byte[32768];
                long total=0;
                for (int n;(n=in.read(buffer))!=-1;) {
                    remaining-=n;
                    total+=n;
                    if (total>LIMIT || remaining<0) throw new IOException("Package exceeds AML import limits.");
                    out.write(buffer,0,n);
                }
            }
            try {
                Mod mod=new Mod(tmp.toFile());
                if (mod.id.matches("con|prn|aux|nul|com[1-9]|lpt[1-9]")) throw new IOException("Reserved Windows name.");
                choices.add(new Candidate(mod));
                tmp=null;
            } catch (IOException | IllegalArgumentException e) {
                // A distribution may include a loader, manager or libraries.
                if (!nested) throw new IOException("Invalid AML mod: "+e.getMessage(),e);
            }
        } finally {
            if (tmp!=null) Files.deleteIfExists(tmp);
        }
    }

    /** Entry point for standalone mod setup. Only import the requested ID. */
    public static void main(String[] args) throws IOException {
        if (args.length != 4) throw new IOException("Expected directory, JAR, mod ID and action.");
        try (ModImport pkg = new ModImport(Paths.get(args[0]), Paths.get(args[1]))) {
            Candidate[] mods = pkg.options();
            if (mods.length != 1 || !mods[0].id().equals(args[2]))
                throw new IOException("Unexpected mod package.");
            Path target = pkg.destination(mods[0]);
            boolean exists = Files.exists(target);
            String state = !exists ? "Install" : target.toString().endsWith(".off") ? "Disabled" : "Update";
            if ("Check".equals(args[3])) System.out.println(state);
            else {
                if (!state.equals(args[3])) throw new IOException("Mod state changed. Check again.");
                pkg.install(mods[0], target, exists);
            }
        }
    }

    public Candidate[] options() { return choices.toArray(new Candidate[0]); }

    public Path destination(Candidate selected) throws IOException {
        if (!choices.contains(selected)) throw new IOException("Invalid selection.");
        Path match=null;
        try (DirectoryStream<Path> files=Files.newDirectoryStream(folder)) {
            for (Path file:files) {
                String name=file.getFileName().toString();
                if (!name.matches(".*\\.jar(\\.off)?")) continue;
                if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) continue;
                Mod current;
                try { current=new Mod(file.toFile()); }
                catch (IOException | IllegalArgumentException invalid) { continue; }
                if (!current.id.equals(selected.id())) continue;
                if (match!=null) throw new IOException("Resolve duplicate copies of "+selected.id()+" first.");
                match=file;
            }
        }
        if (match!=null) return match;
        for (String extension:new String[]{".jar",".jar.off"})
            if (Files.exists(folder.resolve(selected.id()+extension),LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Another file already uses this mod's name.");
        return folder.resolve(selected.id()+".jar");
    }

    public void install(Candidate selected, Path target, boolean replace) throws IOException {
        if (!destination(selected).equals(target)) throw new IOException("Mod list changed. Please retry.");
        Path source=selected.mod.file.toPath();
        if (replace) Files.move(source,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        else Files.move(source,target);
    }

    public void close() throws IOException {
        for (Candidate c:choices) Files.deleteIfExists(c.mod.file.toPath());
    }
}

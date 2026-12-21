import aml.ModImport;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public class ImportTest {
    static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    static void install(Path folder,Path file,String id,boolean update) throws Exception {
        try (ModImport pack=new ModImport(folder,file)) {
            check(pack.options().length==1);
            ModImport.Candidate mod=pack.options()[0];
            check(mod.id().equals(id));
            Path target=pack.destination(mod);
            check(Files.exists(target)==update);
            pack.install(mod,target,update);
        }
    }
    static void reject(Path folder,Path file) throws Exception {
        try (ModImport pack=new ModImport(folder,file)) {
            throw new AssertionError("Unexpected acceptance of "+file);
        } catch (IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        Path out=Paths.get(args[0]), folder=Paths.get(args[1]);
        Path hello=out.resolve("hello.jar"), installed=folder.resolve("hello.jar");
        install(folder,hello,"hello",false);
        check(java.util.Arrays.equals(Files.readAllBytes(hello),Files.readAllBytes(installed)));
        Path off=folder.resolve("custom.jar.off");
        Files.move(installed,off);
        install(folder,hello,"hello",true);
        check(Files.exists(off) && Files.notExists(installed));
        reject(folder,out.resolve("aml-loader.jar"));
        Path bad=Files.write(folder.resolve("broken.zip"),new byte[]{0,1});
        reject(folder,bad);
        Path zip=folder.resolve("test.zip");
        try (ZipOutputStream z=new ZipOutputStream(Files.newOutputStream(zip))) {
            for (String path:new String[]{"../outside.jar","nested/hello.jar","other/loader.jar","readme.txt"}) {
                z.putNextEntry(new ZipEntry(path));
                Files.copy(path.contains("loader")?out.resolve("aml-loader.jar"):hello,z);
                z.closeEntry();
            }
        }
        try (ModImport pack=new ModImport(folder,zip)) {
            check(pack.options().length==2);
        }
        check(Files.notExists(folder.getParent().resolve("outside.jar")));
        if (args.length>2) install(folder,Paths.get(args[2]),"modulegrid",false);
        try (DirectoryStream<Path> files=Files.newDirectoryStream(folder,"*.tmp")) {
            check(!files.iterator().hasNext());
        }
        System.out.println("JAR, ZIP, cancellation, disabled update and invalid input tests passed");
    }
}

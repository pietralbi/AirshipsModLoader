package aml.api;

import java.nio.file.Path;
import java.lang.instrument.ClassFileTransformer;
import java.util.logging.Logger;

public interface ModContext {
    String id();
    String gameVersion();
    Path configDirectory();
    Logger logger();
    void register(String internalClassName, ClassFileTransformer transformer);
}

package gbuild;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.*;

class SmokeTest {

    @Test
    void jarHasMainClassAndIsNotJava8() throws Exception {
        File jar = new File("out/GBuild.jar");
        assertTrue(jar.isFile(), "out/GBuild.jar missing");
        try (JarFile jf = new JarFile(jar)) {
            Manifest mf = jf.getManifest();
            assertEquals("gbuild.GBuildLauncher", mf.getMainAttributes().getValue("Main-Class"));
            String buildJdk = mf.getMainAttributes().getValue("Build-Jdk");
            // G-Earth treats a jar with an .fxml and a missing or 1.8 Build-Jdk as a Java 8 extension
            assertNotNull(buildJdk, "Build-Jdk must be set or G-Earth looks for Java 8");
            assertTrue(buildJdk.startsWith("21"), "Build-Jdk must be 21, was " + buildJdk);
            assertNotNull(jf.getEntry("gbuild/GBuildLauncher.class"));
            assertNotNull(jf.getEntry("gearth/extensions/ExtensionForm.class"), "G-Earth API must be bundled");
        }
    }
}

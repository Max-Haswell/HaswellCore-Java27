package io.github.haswellcore.bootstrap;

import cpw.mods.fml.common.launcher.FMLTweaker;
import net.minecraft.launchwrapper.LaunchClassLoader;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.jar.Attributes;
import java.util.jar.JarInputStream;
import java.util.jar.Manifest;
import java.util.stream.Collectors;

// DO NOT TRY TO LOAD ANY MINECRAFT CLASS FROM HERE, THIS CLASS IS LOADED BEFORE EVERYTHING ON THE SERVER ENTRYPOINT
// Also avoid using streams here
public class HaswellCoreServerMainHook {
    public static final PrintStream originalOut = System.out;
    public static final PrintStream originalErr = System.err;

    public static void relaunchMain(String[] args) throws Exception {
        System.out.println("[HaswellCore] Running pre-launch tweaks");

        File injectFile = new File("inject.properties");
        if (!injectFile.exists()) {
            Properties internalProperties = new Properties();
            try {
                internalProperties.load(HaswellCoreServerMainHook.class.getClassLoader().getResourceAsStream("inject.properties"));
                internalProperties.store(Files.newOutputStream(injectFile.toPath()),
                  "All properties in this file will be injected into System Properties before the server starts. Useful for shared hostings");
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
        Properties propertiesToInject = new Properties();
        try {
            propertiesToInject.load(new FileReader(injectFile));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        for (Map.Entry<Object, Object> entry : propertiesToInject.entrySet()) {
            System.setProperty((String) entry.getKey(), (String) entry.getValue());
        }

        if(System.getProperty("java.class.loader") == null) {
            System.setProperty("rfb.skipClassLoaderCheck", "true");
        }
        System.setProperty("java.util.logging.manager", "io.github.haswellcore.JulLogManager");
        if(!Boolean.getBoolean("haswellcore.skipFixClasspath")) {
            fixClasspathProperty();
        }

        System.out.println("[HaswellCore] Library auto-download removed; booting the server");

        // HaswellCore - ensure UTF-8 console output for non-Latin characters (#562, #568)
        try {
            // Re-wrap stdout/stderr with UTF-8 encoding so Russian text displays correctly
            System.setOut(new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
            System.setErr(new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true, "UTF-8"));
        } catch (java.io.UnsupportedEncodingException e) {
            // UTF-8 should always be available; fall through to original streams
        }
        // Set file.encoding and sun.jnu.encoding to UTF-8 for consistent charset handling
        System.setProperty("file.encoding", "UTF-8");
        System.setProperty("sun.jnu.encoding", "UTF-8");
    }


    public static void serverMain(String[] args) {
        if (Boolean.parseBoolean(System.getProperty("haswellcore.i.know.what.i.am.doing.please.crash.the.server")))
            throw new RuntimeException("haswellcore.i.know.what.i.am.doing.please.crash.the.server=true! If you say so, crashing the server as you asked!");
    }

    private static void fixClasspathProperty() {
        String[] classpath = System.getProperty("java.class.path").split(File.pathSeparator);
        URL location = HaswellCoreServerMainHook.class.getProtectionDomain().getCodeSource().getLocation();
        if(location == null || !location.toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
            return;
        }
        try(JarInputStream input = new JarInputStream(location.openStream())){
            Manifest manifest = input.getManifest();
            String classPathFromManifest = (String) manifest.getMainAttributes().get(new Attributes.Name("Class-Path"));
            if (classPathFromManifest == null) {
                return; // No manifest Class-Path to merge in; leave the property as it is.
            }
            String[] internalClasspath = classPathFromManifest.split(" ");
            //the JVM resolved these against the jar's folder; anyone reading the property resolves them against the working directory
            Path jarFolder = Paths.get(location.toURI()).getParent();
            Set<String> set = new HashSet<>();
            Collections.addAll(set, classpath);
            List<String> allClasspath = new ArrayList<>(classpath.length + internalClasspath.length);
            Collections.addAll(allClasspath, classpath);
            for(String s : internalClasspath) {
                String entry = jarFolder.resolve(s).toString();
                if(!set.contains(entry)) {
                    allClasspath.add(entry);
                }
            }
            System.setProperty("java.class.path", String.join(File.pathSeparator, allClasspath));
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    public static void restoreStreams() {
        System.setOut(originalOut);
        System.setErr(originalErr);
    }
}
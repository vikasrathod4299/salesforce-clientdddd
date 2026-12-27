package com.powertakeoff.salesforce.processor;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;

import javax.annotation.processing.Processor;
import javax.tools.JavaFileObject;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Helpers to run the processor through compile-testing with the consumer build's strict flags. */
final class TestCompiler {

    /**
     * The flags the consuming {@code model} module compiles with. {@code -Xlint:processing} is off there
     * because javac reports the source-retention {@code @Generated} as "unclaimed"; the full
     * {@code -Xlint:all} check of the generated code runs without processing (see {@link #recompile}).
     */
    static final List<String> STRICT = List.of("-Xlint:all,-processing", "-Werror");

    private static final String CLASS_OUTPUT = "/CLASS_OUTPUT/";

    private TestCompiler() {
    }

    static JavaFileObject source(String qualifiedName, String... lines) {
        return JavaFileObjects.forSourceLines(qualifiedName, lines);
    }

    static Compilation compile(JavaFileObject... sources) {
        return compiler(List.of()).compile(sources);
    }

    static Compilation compile(List<String> options, JavaFileObject... sources) {
        return compiler(options).compile(sources);
    }

    static Compiler compiler(List<String> options, Processor... extraProcessors) {
        List<Processor> processors = new ArrayList<>(Arrays.asList(extraProcessors));
        processors.add(new SoqlMetamodelProcessor());
        List<String> all = new ArrayList<>(STRICT);
        all.addAll(options);
        return Compiler.javac().withProcessors(processors).withOptions(all);
    }

    /**
     * Compiles {@code sources} plus every source the processor generated in {@code compilation} again,
     * without annotation processing and with {@code -Xlint:all -Werror}.
     */
    static Compilation recompile(Compilation compilation, JavaFileObject... sources) {
        List<JavaFileObject> all = new ArrayList<>(Arrays.asList(sources));
        for (JavaFileObject generated : compilation.generatedSourceFiles()) {
            try {
                all.add(JavaFileObjects.forSourceString(binaryName(generated),
                        generated.getCharContent(true).toString()));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return Compiler.javac().withOptions("-proc:none", "-Xlint:all", "-Werror").compile(all);
    }

    private static String binaryName(JavaFileObject generated) {
        String path = generated.toUri().getPath();
        String relative = path.substring(path.indexOf("/SOURCE_OUTPUT/") + "/SOURCE_OUTPUT/".length());
        return relative.substring(0, relative.length() - ".java".length()).replace('/', '.');
    }

    /** The test JVM class path plus {@code extra} entries, for {@link Compiler#withClasspath}. */
    static List<File> classpathWith(Path... extra) {
        List<File> files = new ArrayList<>();
        for (Path p : extra) {
            files.add(p.toFile());
        }
        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (!entry.isEmpty()) {
                files.add(new File(entry));
            }
        }
        return files;
    }

    /** Writes every class file and resource generated into CLASS_OUTPUT below {@code dir}. */
    static Path writeClassOutput(Compilation compilation, Path dir) {
        try {
            for (JavaFileObject file : compilation.generatedFiles()) {
                String uri = file.toUri().getPath();
                int at = uri.indexOf(CLASS_OUTPUT);
                if (at < 0) {
                    continue;
                }
                Path target = dir.resolve(uri.substring(at + CLASS_OUTPUT.length()));
                Files.createDirectories(target.getParent());
                try (InputStream in = file.openInputStream()) {
                    Files.copy(in, target);
                }
            }
            return dir;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A class loader over the given output directories, delegating to the test class path (core). */
    static URLClassLoader classLoader(Path... dirs) {
        URL[] urls = new URL[dirs.length];
        try {
            for (int i = 0; i < dirs.length; i++) {
                urls[i] = dirs[i].toUri().toURL();
            }
        } catch (MalformedURLException e) {
            throw new IllegalStateException(e);
        }
        return new URLClassLoader(urls, TestCompiler.class.getClassLoader());
    }
}

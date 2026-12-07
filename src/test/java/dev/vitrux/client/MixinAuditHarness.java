/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client;

import net.fabricmc.api.EnvType;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinErrorHandler;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Starts Fabric Loader without starting Minecraft and loads every class a Vitrux mixin points at, which applies the
 * mixins. A mixin that no longer fits the game or a bundled mod fails here instead of when a player first reaches that
 * class. Run through the {@code verifyMixins} task, with the folders of the compiled mixins as arguments.
 */
public final class MixinAuditHarness {
    /** Packages of mods Vitrux adapts to but does not bring along: their classes are not there to be loaded. */
    private static final Set<String> NOT_BUNDLED = Set.of("baritone.", "com.metallum.", "net.fabricmc.fabric.impl.client.indigo.");

    private MixinAuditHarness() {
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> targets = new TreeMap<>();
        for (String folder : args[0].split(File.pathSeparator)) collectTargets(Path.of(folder, "dev", "vitrux", "client", "mixin"), targets);
        if (targets.isEmpty()) throw new IllegalStateException("No mixins found in " + args[0]);

        ClassLoader loader = startLoader();
        Mixins.registerErrorHandlerClass(Strict.class.getName());

        int loaded = 0, skipped = 0, failed = 0;
        for (Map.Entry<String, String> target : targets.entrySet()) {
            try {
                Class.forName(target.getKey(), false, loader);
                loaded++;
            } catch (ClassNotFoundException e) {
                if (e.getCause() == null && NOT_BUNDLED.stream().anyMatch(target.getKey()::startsWith)) {
                    skipped++;
                } else {
                    failed++;
                    report(target, e);
                }
            } catch (Throwable e) {
                failed++;
                report(target, e);
            }
        }

        System.out.println("Mixin targets: " + targets.size() + ", loaded " + loaded + ", of mods not bundled " + skipped + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    private static ClassLoader startLoader() throws ReflectiveOperationException {
        Class<?> knotClass = Class.forName("net.fabricmc.loader.impl.launch.knot.Knot");
        var constructor = knotClass.getDeclaredConstructor(EnvType.class);
        constructor.setAccessible(true);
        Method init = knotClass.getDeclaredMethod("init", String[].class);
        init.setAccessible(true);

        ClassLoader loader = (ClassLoader) init.invoke(constructor.newInstance(EnvType.CLIENT), (Object) new String[0]);
        Thread.currentThread().setContextClassLoader(loader);
        return loader;
    }

    private static void collectTargets(Path folder, Map<String, String> targets) throws IOException {
        if (!Files.isDirectory(folder)) return;

        List<Path> classes;
        try (Stream<Path> files = Files.walk(folder)) {
            classes = files.filter(file -> file.toString().endsWith(".class")).toList();
        }

        for (Path file : classes) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_CODE);
            if (node.invisibleAnnotations == null) continue;

            String mixin = node.name.substring(node.name.lastIndexOf('/') + 1);
            for (AnnotationNode annotation : node.invisibleAnnotations) {
                if (!annotation.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || annotation.values == null) continue;

                // Names and values alternate: "value" lists classes, "targets" their names
                for (int i = 0; i < annotation.values.size(); i += 2) {
                    Object key = annotation.values.get(i);
                    if (!key.equals("value") && !key.equals("targets")) continue;

                    for (Object target : (List<?>) annotation.values.get(i + 1)) {
                        String name = target instanceof Type type ? type.getClassName() : target.toString().replace('/', '.');
                        targets.merge(name, mixin, (first, second) -> first + ", " + second);
                    }
                }
            }
        }
    }

    private static void report(Map.Entry<String, String> target, Throwable error) {
        System.out.println("FAILED: " + target.getKey() + " (" + target.getValue() + ")");
        for (Throwable cause = error; cause != null; cause = cause.getCause()) System.out.println("    " + cause);
    }

    /** A mixin of Vitrux that cannot be applied is an error here, also where the game would only log it. */
    public static final class Strict implements IMixinErrorHandler {
        @Override
        public ErrorAction onPrepareError(IMixinConfig config, Throwable error, IMixinInfo mixin, ErrorAction action) {
            return strict(config, action);
        }

        @Override
        public ErrorAction onApplyError(String targetClassName, Throwable error, IMixinInfo mixin, ErrorAction action) {
            return strict(mixin.getConfig(), action);
        }

        private static ErrorAction strict(IMixinConfig config, ErrorAction action) {
            return config.getName().startsWith("vitrux-client") ? ErrorAction.ERROR : action;
        }
    }
}

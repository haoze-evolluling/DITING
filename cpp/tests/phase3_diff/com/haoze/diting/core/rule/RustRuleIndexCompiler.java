package com.haoze.diting.core.rule;

public final class RustRuleIndexCompiler {
    public native byte[] compile(byte[] packed, boolean dedupeHierarchy);

    public native boolean compileFile(String packedPath, String outputPath, boolean dedupeHierarchy);
}

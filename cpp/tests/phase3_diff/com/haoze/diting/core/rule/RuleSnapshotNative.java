package com.haoze.diting.core.rule;

public final class RuleSnapshotNative {
    public native byte[] build(byte[] packed);

    public native boolean buildFile(String packedPath, String outputPath);
}
